package za.selvedge.factfind;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.DecimalNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import za.selvedge.clients.Client;
import za.selvedge.clients.ClientRepository;
import za.selvedge.clients.ClientService;
import za.selvedge.factfind.FactFindCalculator.Summary;
import za.selvedge.households.HouseholdMember;
import za.selvedge.households.HouseholdMemberRepository;
import za.selvedge.identity.AppUser;
import za.selvedge.identity.AppUserRepository;
import za.selvedge.platform.audit.AuditService;
import za.selvedge.platform.security.CurrentUser;
import za.selvedge.platform.security.Permission;
import za.selvedge.platform.web.ApiExceptions;

@Service
public class FactFindService {

    /** Section names for the audit trail, in the order they appear on screen. */
    private static final Map<String, Function<FactFindData, Object>> SECTIONS = new LinkedHashMap<>();

    static {
        SECTIONS.put("Employment and health", FactFindData::employment);
        SECTIONS.put("Dependants", FactFindData::dependants);
        SECTIONS.put("Income", FactFindData::income);
        SECTIONS.put("Expenses", FactFindData::expenses);
        SECTIONS.put("Assets", FactFindData::assets);
        SECTIONS.put("Liabilities", FactFindData::liabilities);
        SECTIONS.put("Cover", FactFindData::cover);
        SECTIONS.put("Goals", FactFindData::goals);
        SECTIONS.put("Estate", FactFindData::estate);
        SECTIONS.put("Client's own words", FactFindData::clientNotes);
    }

    private final FactFindRepository drafts;
    private final FactFindVersionRepository versions;
    private final ClientService clients;
    private final ClientRepository clientRepository;
    private final HouseholdMemberRepository householdMembers;
    private final AppUserRepository users;
    private final AuditService audit;
    private final JsonMapper objectMapper;

    public FactFindService(FactFindRepository drafts, FactFindVersionRepository versions, ClientService clients,
                           ClientRepository clientRepository, HouseholdMemberRepository householdMembers,
                           AppUserRepository users, AuditService audit, JsonMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.drafts = drafts;
        this.versions = versions;
        this.clients = clients;
        this.clientRepository = clientRepository;
        this.householdMembers = householdMembers;
        this.users = users;
        this.audit = audit;
    }

    public record VersionInfo(int versionNo, Instant completedAt, String completedByName, String note) {
    }

    public record DraftView(UUID id, UUID clientId, FactFindData data, Summary summary, long lockVersion,
                            int latestVersionNo, boolean changedSinceVersion, Instant updatedAt,
                            String updatedByName, List<VersionInfo> versions) {
    }

    public record VersionView(int versionNo, FactFindData data, Summary summary, String calculatorVersion,
                              String note, Instant completedAt, String completedByName) {
    }

    @Transactional(readOnly = true)
    public Optional<DraftView> get(UUID clientId) {
        clients.requireVisible(clientId);
        return drafts.findByClientId(clientId).map(this::view);
    }

    /** Starts a fact find, pre-filling dependants from the client's household. */
    @Transactional
    public DraftView start(UUID clientId) {
        CurrentUser me = CurrentUser.get();
        Client client = factFindClient(clientId);
        if (drafts.findByClientId(clientId).isPresent()) {
            throw new ApiExceptions.Conflict("This client already has a fact find.");
        }
        FactFindData data = FactFindData.empty().withDependants(dependantsFromHousehold(client, me));
        FactFind draft = drafts.saveAndFlush(new FactFind(me.firmId(), clientId, data, me.userId()));
        audit.write("FACT_FIND_STARTED", "CLIENT", clientId, "Started fact find for " + client.displayName(),
                data.dependants().isEmpty() ? null
                        : Map.of("dependantsFromHousehold", data.dependants().size()));
        return view(draft);
    }

    @Transactional
    public DraftView save(UUID clientId, FactFindData data, long lockVersion) {
        CurrentUser me = CurrentUser.get();
        Client client = factFindClient(clientId);
        FactFind draft = requireDraft(clientId);
        checkLock(draft, lockVersion);
        List<String> changed = changedSections(draft.getData(), data);
        if (!changed.isEmpty()) {
            draft.edit(data, me.userId());
            drafts.saveAndFlush(draft);
            audit.write("FACT_FIND_UPDATED", "CLIENT", clientId,
                    "Updated fact find for " + client.displayName(), Map.of("sections", changed));
        }
        return view(draft);
    }

    /** Freezes the draft as the next numbered version, once nothing required is missing. */
    @Transactional
    public DraftView complete(UUID clientId, String note, long lockVersion) {
        CurrentUser me = CurrentUser.get();
        if (!me.can(Permission.FACT_FIND_COMPLETE)) {
            throw new ApiExceptions.Forbidden("Only an adviser or practice manager can complete a fact find.");
        }
        Client client = factFindClient(clientId);
        FactFind draft = requireDraft(clientId);
        checkLock(draft, lockVersion);
        if (!draft.isChangedSinceVersion()) {
            throw new ApiExceptions.Conflict("Nothing has changed since version " + draft.getLatestVersionNo() + ".");
        }
        Summary summary = FactFindCalculator.summarise(draft.getData(), today());
        if (!summary.missing().isEmpty()) {
            throw new ApiExceptions.BadRequest("Before completing, capture: " + String.join("; ", summary.missing()) + ".");
        }
        int versionNo = draft.nextVersion();
        String cleanNote = note == null || note.isBlank() ? null : note.trim();
        versions.save(new FactFindVersion(draft, versionNo, summary, cleanNote, me.userId()));
        drafts.saveAndFlush(draft);
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("version", versionNo);
        if (cleanNote != null) {
            details.put("note", cleanNote);
        }
        audit.write("FACT_FIND_COMPLETED", "CLIENT", clientId,
                "Completed fact find version " + versionNo + " for " + client.displayName(), details);
        return view(draft);
    }

    @Transactional(readOnly = true)
    public VersionView version(UUID clientId, int versionNo) {
        clients.requireVisible(clientId);
        FactFind draft = requireDraft(clientId);
        FactFindVersion v = versions.findByFactFindIdAndVersionNo(draft.getId(), versionNo)
                .orElseThrow(() -> new ApiExceptions.NotFound("Version not found."));
        return new VersionView(v.getVersionNo(), v.getData(), v.getSummary(), v.getCalculatorVersion(), v.getNote(),
                v.getCompletedAt(), userName(v.getCompletedBy()));
    }

    // -----------------------------------------------------------------------------------------

    /**
     * Sections whose content differs. Compared as canonical JSON so that equal amounts written
     * differently (60000, 60000.00, 6E+4) do not count as a change.
     */
    List<String> changedSections(FactFindData before, FactFindData after) {
        List<String> changed = new ArrayList<>();
        SECTIONS.forEach((name, section) -> {
            if (!canonical(section.apply(before)).equals(canonical(section.apply(after)))) {
                changed.add(name);
            }
        });
        return changed;
    }

    private JsonNode canonical(Object value) {
        return normalise(objectMapper.valueToTree(value));
    }

    private static JsonNode normalise(JsonNode node) {
        if (node.isNumber()) {
            return DecimalNode.valueOf(node.decimalValue().stripTrailingZeros());
        }
        if (node.isObject()) {
            ObjectNode copy = JsonNodeFactory.instance.objectNode();
            node.properties().forEach(e -> {
                if (!e.getValue().isNull()) {
                    copy.set(e.getKey(), normalise(e.getValue()));
                }
            });
            return copy;
        }
        if (node.isArray()) {
            ArrayNode copy = JsonNodeFactory.instance.arrayNode();
            node.forEach(item -> copy.add(normalise(item)));
            return copy;
        }
        return node;
    }

    private List<FactFindData.Dependant> dependantsFromHousehold(Client client, CurrentUser me) {
        Optional<HouseholdMember> membership = householdMembers.findByClientId(client.getId());
        if (membership.isEmpty()) {
            return List.of();
        }
        List<HouseholdMember> dependants = householdMembers.findByHouseholdId(membership.get().getHouseholdId())
                .stream()
                .filter(m -> m.getRelationship() == HouseholdMember.Relationship.DEPENDANT)
                .filter(m -> !m.getClientId().equals(client.getId()))
                .toList();
        if (dependants.isEmpty()) {
            return List.of();
        }
        return clientRepository.findByIdIn(dependants.stream().map(HouseholdMember::getClientId).toList()).stream()
                .filter(c -> clients.canSee(me, c))
                .map(c -> new FactFindData.Dependant(UUID.randomUUID().toString(), c.displayName(),
                        c.getDateOfBirth(), FactFindData.DependantRelationship.CHILD, null))
                .toList();
    }

    private DraftView view(FactFind d) {
        List<FactFindVersion> history = versions.findByFactFindIdOrderByVersionNoDesc(d.getId());
        Map<UUID, String> names = names(history.stream().map(FactFindVersion::getCompletedBy).toList(), d.getUpdatedBy());
        return new DraftView(d.getId(), d.getClientId(), d.getData(), FactFindCalculator.summarise(d.getData(), today()),
                d.getLockVersion(), d.getLatestVersionNo(), d.isChangedSinceVersion(), d.getUpdatedAt(),
                names.get(d.getUpdatedBy()),
                history.stream().map(v -> new VersionInfo(v.getVersionNo(), v.getCompletedAt(),
                        names.get(v.getCompletedBy()), v.getNote())).toList());
    }

    private Map<UUID, String> names(List<UUID> ids, UUID extra) {
        List<UUID> all = new ArrayList<>(ids);
        if (extra != null) {
            all.add(extra);
        }
        if (all.isEmpty()) {
            return Map.of();
        }
        return users.findByFirmIdAndIdIn(CurrentUser.get().firmId(), all).stream()
                .collect(Collectors.toMap(AppUser::getId, AppUser::getFullName));
    }

    private String userName(UUID id) {
        return names(List.of(id), null).get(id);
    }

    private FactFind requireDraft(UUID clientId) {
        return drafts.findByClientId(clientId)
                .orElseThrow(() -> new ApiExceptions.NotFound("This client has no fact find yet."));
    }

    private static void checkLock(FactFind draft, long lockVersion) {
        if (draft.getLockVersion() != lockVersion) {
            throw new ApiExceptions.Conflict("Someone else saved this fact find. Reload it and try again.");
        }
    }

    private static LocalDate today() {
        return LocalDate.now(ClientService.SA_ZONE);
    }

    /** Fact finds are about people: trusts and companies are described through their related parties. */
    private Client factFindClient(UUID clientId) {
        Client client = clients.requireEditable(clientId);
        if (!client.isIndividual()) {
            throw new ApiExceptions.BadRequest("Fact finds are for individual clients, not trusts or companies.");
        }
        return client;
    }
}
