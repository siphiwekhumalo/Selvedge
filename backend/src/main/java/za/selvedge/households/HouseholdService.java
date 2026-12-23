package za.selvedge.households;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import za.selvedge.clients.Client;
import za.selvedge.clients.ClientRepository;
import za.selvedge.clients.ClientService;
import za.selvedge.platform.audit.AuditService;
import za.selvedge.platform.security.CurrentUser;
import za.selvedge.platform.web.ApiExceptions;

/**
 * Households group individual clients. A member in a restricted file the user cannot open is left
 * out of everything this class returns, not masked, so nothing shows that the member exists. A
 * household with no member the user can see is treated as if it did not exist. Changes made by
 * such a user keep the members they cannot see as they are.
 */
@Service
public class HouseholdService {

    private final HouseholdRepository households;
    private final HouseholdMemberRepository members;
    private final ClientRepository clients;
    private final ClientService clientService;
    private final AuditService audit;

    public HouseholdService(HouseholdRepository households, HouseholdMemberRepository members,
                            ClientRepository clients, ClientService clientService, AuditService audit) {
        this.households = households;
        this.members = members;
        this.clients = clients;
        this.clientService = clientService;
        this.audit = audit;
    }

    public record MemberInput(UUID clientId, HouseholdMember.Relationship relationship) {
    }

    public record MemberView(UUID clientId, HouseholdMember.Relationship relationship, String displayName) {
    }

    public record HouseholdView(UUID id, String name, long version, List<MemberView> members) {
    }

    @Transactional(readOnly = true)
    public List<HouseholdView> list(String query) {
        List<Household> all = households.findAllByOrderByNameAsc();
        Map<UUID, List<HouseholdMember>> byHousehold = members
                .findByHouseholdIdIn(all.stream().map(Household::getId).toList()).stream()
                .collect(Collectors.groupingBy(HouseholdMember::getHouseholdId));
        Map<UUID, Client> clientsById = clientsFor(byHousehold.values().stream().flatMap(List::stream).toList());
        String q = query == null ? "" : query.trim().toLowerCase();
        return all.stream()
                .map(h -> view(h, byHousehold.getOrDefault(h.getId(), List.of()), clientsById))
                .filter(v -> !v.members().isEmpty())
                .filter(v -> q.isEmpty() || v.name().toLowerCase().contains(q)
                        || v.members().stream().anyMatch(m -> m.displayName().toLowerCase().contains(q)))
                .toList();
    }

    @Transactional(readOnly = true)
    public HouseholdView get(UUID id) {
        Household h = households.findById(id).orElseThrow(HouseholdService::notFound);
        List<HouseholdMember> list = members.findByHouseholdId(id);
        HouseholdView view = view(h, list, clientsFor(list));
        if (view.members().isEmpty()) {
            throw notFound();
        }
        return view;
    }

    @Transactional(readOnly = true)
    public Optional<HouseholdView> forClient(UUID clientId) {
        clientService.requireVisible(clientId);
        return members.findByClientId(clientId).map(m -> get(m.getHouseholdId()));
    }

    @Transactional
    public HouseholdView create(String name, List<MemberInput> input) {
        CurrentUser me = CurrentUser.get();
        validate(input, null, List.of());
        Household h = households.save(new Household(me.firmId(), name.trim()));
        input.forEach(m -> members.save(new HouseholdMember(h.getId(), m.clientId(), me.firmId(), m.relationship())));
        members.flush();
        HouseholdView view = get(h.getId());
        audit.write("HOUSEHOLD_CREATED", "HOUSEHOLD", h.getId(), "Created household " + h.getName(),
                Map.of("members", describe(view)), ids(view));
        auditJoined(view, input);
        return view;
    }

    @Transactional
    public HouseholdView update(UUID id, String name, List<MemberInput> input, Long version) {
        CurrentUser me = CurrentUser.get();
        Household h = households.lockById(id).orElseThrow(HouseholdService::notFound);
        HouseholdView before = get(id); // 404 if the user can see no member
        if (version == null || version != h.getVersion()) {
            throw new ApiExceptions.Conflict("Someone else changed this household. Reload it and try again.");
        }
        Set<UUID> visibleBefore = ids(before);
        List<HouseholdMember> hidden = members.findByHouseholdId(id).stream()
                .filter(m -> !visibleBefore.contains(m.getClientId()))
                .toList();
        validate(input, id, hidden);

        Set<UUID> newIds = input.stream().map(MemberInput::clientId).collect(Collectors.toSet());
        members.deleteAll(members.findByHouseholdId(id).stream()
                .filter(m -> visibleBefore.contains(m.getClientId()))
                .toList());
        members.flush();
        input.forEach(m -> members.save(new HouseholdMember(id, m.clientId(), me.firmId(), m.relationship())));
        h.setName(name.trim());
        h.bumpVersion();
        households.saveAndFlush(h);

        HouseholdView after = get(id);
        Map<String, Object> changes = AuditService.diff(
                Map.of("name", before.name(), "members", describe(before)),
                Map.of("name", after.name(), "members", describe(after)));
        if (!changes.isEmpty()) {
            Set<UUID> involved = new HashSet<>(visibleBefore);
            involved.addAll(newIds);
            audit.write("HOUSEHOLD_UPDATED", "HOUSEHOLD", id, "Updated household " + h.getName(), changes, involved);
        }
        auditJoined(after, input.stream().filter(m -> !visibleBefore.contains(m.clientId())).toList());
        visibleBefore.stream().filter(cid -> !newIds.contains(cid)).forEach(cid ->
                audit.write("HOUSEHOLD_LEFT", "CLIENT", cid, "Removed from household " + h.getName()));
        return after;
    }

    /**
     * Removes every member the user can see. The household itself goes only when no members are
     * left; members in files the user cannot open stay where they are.
     */
    @Transactional
    public void dissolve(UUID id) {
        Household h = households.lockById(id).orElseThrow(HouseholdService::notFound);
        HouseholdView view = get(id);
        Set<UUID> visible = ids(view);
        List<HouseholdMember> current = members.findByHouseholdId(id);
        members.deleteAll(current.stream().filter(m -> visible.contains(m.getClientId())).toList());
        members.flush();
        boolean emptied = current.stream().allMatch(m -> visible.contains(m.getClientId()));
        if (emptied) {
            households.delete(h);
        } else {
            promotePrimaryIfMissing(id);
            h.bumpVersion();
            households.saveAndFlush(h);
        }
        audit.write("HOUSEHOLD_DISSOLVED", "HOUSEHOLD", id, "Dissolved household " + h.getName(),
                Map.of("members", describe(view)), visible);
        visible.forEach(cid -> audit.write("HOUSEHOLD_LEFT", "CLIENT", cid,
                "Removed from household " + h.getName() + " (dissolved)"));
    }

    /** Runs inside the erasure transaction: the erased client leaves their household. */
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onClientErasing(ClientService.ClientErasing event) {
        members.findByClientId(event.clientId()).ifPresent(membership -> {
            UUID householdId = membership.getHouseholdId();
            Household h = households.lockById(householdId).orElseThrow();
            members.delete(membership);
            members.flush();
            List<HouseholdMember> remaining = members.findByHouseholdId(householdId);
            if (remaining.isEmpty()) {
                households.delete(h);
                audit.write("HOUSEHOLD_DISSOLVED", "HOUSEHOLD", householdId,
                        "Dissolved a household when its last member's information was erased");
            } else {
                promotePrimaryIfMissing(householdId);
                h.bumpVersion();
                households.saveAndFlush(h);
                audit.write("HOUSEHOLD_UPDATED", "HOUSEHOLD", householdId,
                        "Removed a member whose information was erased", null,
                        remaining.stream().map(HouseholdMember::getClientId).toList());
            }
        });
    }

    // -----------------------------------------------------------------------------------------

    /**
     * The members the user sends are the visible part of the household; hidden members are kept.
     * The primary rule is checked over both, with the same message either way.
     */
    private void validate(List<MemberInput> input, UUID householdId, List<HouseholdMember> hidden) {
        if (input == null || input.isEmpty()) {
            throw new ApiExceptions.BadRequest("A household needs at least one member.");
        }
        long primaries = input.stream().filter(m -> m.relationship() == HouseholdMember.Relationship.PRIMARY).count()
                + hidden.stream().filter(m -> m.getRelationship() == HouseholdMember.Relationship.PRIMARY).count();
        if (primaries != 1) {
            throw new ApiExceptions.BadRequest("A household needs exactly one primary member.");
        }
        Set<UUID> seen = new HashSet<>();
        for (MemberInput m : input) {
            if (m.clientId() == null || m.relationship() == null) {
                throw new ApiExceptions.BadRequest("Each member needs a client and a relationship.");
            }
            if (!seen.add(m.clientId())) {
                throw new ApiExceptions.BadRequest("A client can only appear once in a household.");
            }
            Client c = clientService.requireEditable(m.clientId());
            if (!c.isIndividual()) {
                throw new ApiExceptions.BadRequest(c.displayName()
                        + " is a trust or company. Link it to people as a related party instead.");
            }
            members.findByClientId(m.clientId())
                    .filter(existing -> !existing.getHouseholdId().equals(householdId))
                    .ifPresent(existing -> {
                        throw new ApiExceptions.Conflict(c.displayName() + " already belongs to another household.");
                    });
        }
    }

    /** Makes a spouse or partner, failing that the first remaining member, the primary. */
    private void promotePrimaryIfMissing(UUID householdId) {
        List<HouseholdMember> remaining = members.findByHouseholdId(householdId);
        if (remaining.isEmpty()
                || remaining.stream().anyMatch(m -> m.getRelationship() == HouseholdMember.Relationship.PRIMARY)) {
            return;
        }
        HouseholdMember next = remaining.stream()
                .min(Comparator.comparing(HouseholdMember::getRelationship))
                .orElseThrow();
        next.setRelationship(HouseholdMember.Relationship.PRIMARY);
        members.saveAndFlush(next);
    }

    private Map<UUID, Client> clientsFor(List<HouseholdMember> list) {
        return clients.findByIdIn(list.stream().map(HouseholdMember::getClientId).toList()).stream()
                .collect(Collectors.toMap(Client::getId, Function.identity()));
    }

    private HouseholdView view(Household h, List<HouseholdMember> list, Map<UUID, Client> clientsById) {
        CurrentUser me = CurrentUser.get();
        List<MemberView> views = new ArrayList<>();
        list.stream()
                .sorted(Comparator.comparing(HouseholdMember::getRelationship))
                .forEach(m -> {
                    Client c = clientsById.get(m.getClientId());
                    if (c != null && clientService.canSee(me, c)) {
                        views.add(new MemberView(m.getClientId(), m.getRelationship(), c.displayName()));
                    }
                });
        return new HouseholdView(h.getId(), h.getName(), h.getVersion(), List.copyOf(views));
    }

    private static Set<UUID> ids(HouseholdView v) {
        return v.members().stream().map(MemberView::clientId).collect(Collectors.toCollection(java.util.LinkedHashSet::new));
    }

    private static Map<String, String> describe(HouseholdView v) {
        Map<String, String> m = new LinkedHashMap<>();
        v.members().forEach(member -> m.put(member.clientId().toString(),
                member.displayName() + " (" + member.relationship().name() + ")"));
        return m;
    }

    private void auditJoined(HouseholdView view, List<MemberInput> added) {
        added.forEach(m -> audit.write("HOUSEHOLD_JOINED", "CLIENT", m.clientId(), "Added to household " + view.name(),
                Map.of("household", view.name(), "relationship", m.relationship().name())));
    }

    private static ApiExceptions.NotFound notFound() {
        return new ApiExceptions.NotFound("Household not found.");
    }
}
