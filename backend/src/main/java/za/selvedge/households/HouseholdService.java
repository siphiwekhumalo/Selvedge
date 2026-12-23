package za.selvedge.households;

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

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import za.selvedge.clients.Client;
import za.selvedge.clients.ClientRepository;
import za.selvedge.clients.ClientService;
import za.selvedge.platform.audit.AuditService;
import za.selvedge.platform.security.CurrentUser;
import za.selvedge.platform.web.ApiExceptions;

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

    /** A household member as the current user may see it: restricted clients appear without details. */
    public record MemberView(UUID clientId, HouseholdMember.Relationship relationship, String displayName,
                             boolean visible) {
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
                .filter(v -> q.isEmpty() || v.name().toLowerCase().contains(q)
                        || v.members().stream().anyMatch(m -> m.visible() && m.displayName().toLowerCase().contains(q)))
                .toList();
    }

    @Transactional(readOnly = true)
    public HouseholdView get(UUID id) {
        Household h = households.findById(id).orElseThrow(HouseholdService::notFound);
        List<HouseholdMember> list = members.findByHouseholdId(id);
        return view(h, list, clientsFor(list));
    }

    @Transactional(readOnly = true)
    public Optional<HouseholdView> forClient(UUID clientId) {
        clientService.requireVisible(clientId);
        return members.findByClientId(clientId).map(m -> get(m.getHouseholdId()));
    }

    @Transactional
    public HouseholdView create(String name, List<MemberInput> input) {
        CurrentUser me = CurrentUser.get();
        validate(input, null);
        Household h = households.save(new Household(me.firmId(), name.trim()));
        input.forEach(m -> members.save(new HouseholdMember(h.getId(), m.clientId(), me.firmId(), m.relationship())));
        members.flush();
        HouseholdView view = get(h.getId());
        audit.write("HOUSEHOLD_CREATED", "HOUSEHOLD", h.getId(), "Created household " + h.getName(),
                Map.of("members", describe(view)));
        auditMembers(view, "HOUSEHOLD_JOINED", "Added to household " + h.getName(), input);
        return view;
    }

    @Transactional
    public HouseholdView update(UUID id, String name, List<MemberInput> input, Long version) {
        CurrentUser me = CurrentUser.get();
        Household h = households.lockById(id).orElseThrow(HouseholdService::notFound);
        if (version == null || version != h.getVersion()) {
            throw new ApiExceptions.Conflict("Someone else changed this household. Reload it and try again.");
        }
        List<HouseholdMember> current = members.findByHouseholdId(id);
        // A user must be able to see every member they are keeping, adding or removing.
        current.forEach(m -> clientService.requireVisible(m.getClientId()));
        validate(input, id);

        HouseholdView before = get(id);
        Set<UUID> oldIds = current.stream().map(HouseholdMember::getClientId).collect(Collectors.toSet());
        Set<UUID> newIds = input.stream().map(MemberInput::clientId).collect(Collectors.toSet());

        members.deleteByHouseholdId(id);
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
            audit.write("HOUSEHOLD_UPDATED", "HOUSEHOLD", id, "Updated household " + h.getName(), changes);
        }
        auditMembers(after, "HOUSEHOLD_JOINED", "Added to household " + h.getName(),
                input.stream().filter(m -> !oldIds.contains(m.clientId())).toList());
        oldIds.stream().filter(cid -> !newIds.contains(cid)).forEach(cid ->
                audit.write("HOUSEHOLD_LEFT", "CLIENT", cid, "Removed from household " + h.getName()));
        return after;
    }

    @Transactional
    public void dissolve(UUID id) {
        Household h = households.lockById(id).orElseThrow(HouseholdService::notFound);
        List<HouseholdMember> current = members.findByHouseholdId(id);
        current.forEach(m -> clientService.requireVisible(m.getClientId()));
        members.deleteByHouseholdId(id);
        households.delete(h);
        audit.write("HOUSEHOLD_DISSOLVED", "HOUSEHOLD", id, "Dissolved household " + h.getName());
        current.forEach(m -> audit.write("HOUSEHOLD_LEFT", "CLIENT", m.getClientId(),
                "Removed from household " + h.getName() + " (dissolved)"));
    }

    // -----------------------------------------------------------------------------------------

    private void validate(List<MemberInput> input, UUID householdId) {
        if (input == null || input.isEmpty()) {
            throw new ApiExceptions.BadRequest("A household needs at least one member.");
        }
        long primaries = input.stream().filter(m -> m.relationship() == HouseholdMember.Relationship.PRIMARY).count();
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
            Client c = clientService.requireVisible(m.clientId());
            members.findByClientId(m.clientId())
                    .filter(existing -> !existing.getHouseholdId().equals(householdId))
                    .ifPresent(existing -> {
                        throw new ApiExceptions.Conflict(c.displayName() + " already belongs to another household.");
                    });
        }
    }

    private Map<UUID, Client> clientsFor(List<HouseholdMember> list) {
        return clients.findByIdIn(list.stream().map(HouseholdMember::getClientId).toList()).stream()
                .collect(Collectors.toMap(Client::getId, Function.identity()));
    }

    private HouseholdView view(Household h, List<HouseholdMember> list, Map<UUID, Client> clientsById) {
        CurrentUser me = CurrentUser.get();
        List<MemberView> views = list.stream()
                .sorted(Comparator.comparing(HouseholdMember::getRelationship))
                .map(m -> {
                    Client c = clientsById.get(m.getClientId());
                    boolean visible = c != null && clientService.canSee(me, c);
                    return new MemberView(m.getClientId(), m.getRelationship(),
                            visible ? c.displayName() : "Restricted client", visible);
                })
                .toList();
        return new HouseholdView(h.getId(), h.getName(), h.getVersion(), views);
    }

    private static Map<String, String> describe(HouseholdView v) {
        Map<String, String> m = new LinkedHashMap<>();
        v.members().forEach(member -> m.put(member.clientId().toString(),
                member.displayName() + " (" + member.relationship().name() + ")"));
        return m;
    }

    private void auditMembers(HouseholdView view, String action, String summary, List<MemberInput> added) {
        added.forEach(m -> audit.write(action, "CLIENT", m.clientId(), summary,
                Map.of("household", view.name(), "relationship", m.relationship().name())));
    }

    private static ApiExceptions.NotFound notFound() {
        return new ApiExceptions.NotFound("Household not found.");
    }
}
