package za.selvedge.clients;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Subquery;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import za.selvedge.identity.AppUser;
import za.selvedge.identity.AppUserRepository;
import za.selvedge.identity.FirmRepository;
import za.selvedge.platform.audit.AuditService;
import za.selvedge.platform.security.CurrentUser;
import za.selvedge.platform.security.Permission;
import za.selvedge.platform.security.Role;
import za.selvedge.platform.web.ApiExceptions;

/**
 * The client record. Firm separation is enforced by the database; this class adds the rules for
 * restricted files: a restricted file is visible only to its adviser, to users granted access, and
 * to users who supervise all files (compliance). Nothing this class returns, including error
 * messages, may reveal that a file the user cannot see exists.
 */
@Service
public class ClientService {

    public static final ZoneId SA_ZONE = ZoneId.of("Africa/Johannesburg");

    private final ClientRepository clients;
    private final ClientAccessGrantRepository grants;
    private final ClientRelationshipRepository relationships;
    private final AppUserRepository users;
    private final FirmRepository firms;
    private final AuditService audit;
    private final ApplicationEventPublisher events;
    private final EntityManager em;

    public ClientService(ClientRepository clients, ClientAccessGrantRepository grants,
                         ClientRelationshipRepository relationships, AppUserRepository users, FirmRepository firms,
                         AuditService audit, ApplicationEventPublisher events, EntityManager em) {
        this.clients = clients;
        this.grants = grants;
        this.relationships = relationships;
        this.users = users;
        this.firms = firms;
        this.audit = audit;
        this.events = events;
        this.em = em;
    }

    public record SearchCriteria(String query, Client.Status status, UUID adviserId, Client.Kind kind,
                                 boolean dueForErasure) {
        public SearchCriteria(String query, Client.Status status, UUID adviserId) {
            this(query, status, adviserId, null, false);
        }
    }

    /** Published inside the erasure transaction so other modules can remove their links first. */
    public record ClientErasing(UUID clientId) {
    }

    @Transactional(readOnly = true)
    public Page<Client> search(SearchCriteria criteria, Pageable pageable) {
        CurrentUser me = CurrentUser.get();
        LocalDate cutoff = null;
        if (criteria.dueForErasure()) {
            if (!me.can(Permission.RETENTION_MANAGE) && !me.can(Permission.CLIENT_ERASE)) {
                throw new ApiExceptions.Forbidden("Only practice managers and compliance can review retention.");
            }
            cutoff = today().minusYears(retentionYears());
        }
        return clients.findAll(visibleTo(me).and(matching(criteria, cutoff)), pageable);
    }

    /** Opens a client file. Opening is recorded in the audit trail. */
    @Transactional
    public Client open(UUID id) {
        Client client = requireVisible(id);
        audit.write("CLIENT_VIEWED", "CLIENT", client.getId(), "Opened " + client.displayName());
        return client;
    }

    @Transactional(readOnly = true)
    public Client requireVisible(UUID id) {
        CurrentUser me = CurrentUser.get();
        Client client = clients.findById(id).orElseThrow(ClientService::notFound);
        if (!canSee(me, client)) {
            throw notFound();
        }
        return client;
    }

    /** Visible and not erased: the only state in which a client's details may change. */
    @Transactional(readOnly = true)
    public Client requireEditable(UUID id) {
        Client client = requireVisible(id);
        if (client.isErased()) {
            throw new ApiExceptions.Conflict("This client's personal information has been erased.");
        }
        return client;
    }

    @Transactional
    public Client create(ClientInput input) {
        CurrentUser me = CurrentUser.get();
        Client client = new Client(me.firmId(), input.kind() == null ? Client.Kind.INDIVIDUAL : input.kind());
        apply(client, input, me);
        if (client.getAdviserId() == null && me.role() == Role.ADVISER) {
            client.setAdviserId(me.userId());
        }
        List<Client> hiddenDuplicates = checkDuplicates(client, me);
        clients.save(client);
        audit.write("CLIENT_CREATED", "CLIENT", client.getId(), "Created client " + client.displayName(),
                AuditService.diff(Map.of(), client.auditSnapshot()));
        flagHiddenDuplicates(client, hiddenDuplicates);
        return client;
    }

    @Transactional
    public Client update(UUID id, ClientInput input) {
        CurrentUser me = CurrentUser.get();
        Client client = requireEditable(id);
        if (input.version() == null) {
            throw new ApiExceptions.BadRequest("version is required when updating a client.");
        }
        if (input.version() != client.getVersion()) {
            throw new ApiExceptions.Conflict("Someone else changed this client. Reload it and try again.");
        }
        if (input.kind() != null && input.kind() != client.getKind()) {
            throw new ApiExceptions.BadRequest("A client's type cannot be changed. Create a new client instead.");
        }
        Map<String, Object> before = client.auditSnapshot();
        apply(client, input, me);
        Map<String, Object> changes = AuditService.diff(before, client.auditSnapshot());
        if (!changes.isEmpty()) {
            boolean identityChanged = changes.containsKey("idNumber") || changes.containsKey("registrationNumber");
            List<Client> hiddenDuplicates = identityChanged ? checkDuplicates(client, me) : List.of();
            client.touch();
            clients.saveAndFlush(client);
            audit.write("CLIENT_UPDATED", "CLIENT", client.getId(), "Updated " + client.displayName(), changes);
            flagHiddenDuplicates(client, hiddenDuplicates);
        }
        return client;
    }

    /** Restricts or opens a client file and sets who, beyond the adviser and compliance, may open it. */
    @Transactional
    public Client setAccess(UUID id, boolean restricted, Set<UUID> userIds) {
        CurrentUser me = CurrentUser.get();
        Client client = requireEditable(id);
        if (!me.can(Permission.CLIENT_RESTRICT)
                || (me.role() == Role.ADVISER && !me.userId().equals(client.getAdviserId()))) {
            throw new ApiExceptions.Forbidden("Only the client's adviser or a practice manager can change access.");
        }
        Set<UUID> allowed = new HashSet<>(userIds == null ? Set.of() : userIds);
        if (restricted && !me.can(Permission.CLIENT_READ_ALL_RESTRICTED) && !me.userId().equals(client.getAdviserId())) {
            allowed.add(me.userId()); // never lock yourself out of a file you are restricting
        }
        List<AppUser> found = allowed.isEmpty() ? List.of() : users.findByFirmIdAndIdIn(me.firmId(), allowed);
        if (found.size() != allowed.size()) {
            throw new ApiExceptions.BadRequest("Access can only be granted to users in your firm.");
        }

        boolean wasRestricted = client.isRestricted();
        List<String> before = grantNames(client.getId());
        grants.deleteByClientId(client.getId());
        grants.flush();
        if (restricted) {
            found.forEach(u -> grants.save(new ClientAccessGrant(client.getId(), u.getId(), me.firmId(), me.userId())));
        }
        client.setRestricted(restricted);
        client.touch();
        clients.saveAndFlush(client);
        List<String> after = restricted ? found.stream().map(AppUser::getFullName).sorted().toList() : List.of();

        String summary = restricted == wasRestricted
                ? "Changed who can open " + client.displayName()
                : (restricted ? "Restricted " : "Removed restriction on ") + client.displayName();
        audit.write(restricted ? "CLIENT_RESTRICTED" : "CLIENT_UNRESTRICTED", "CLIENT", client.getId(), summary,
                AuditService.diff(Map.of("restricted", wasRestricted, "grantedTo", before),
                        Map.of("restricted", restricted, "grantedTo", after)));
        return client;
    }

    @Transactional(readOnly = true)
    public List<ClientAccessGrant> grantsFor(UUID clientId) {
        return grants.findByClientId(clientId);
    }

    // ---- Retention and erasure (POPIA) ------------------------------------------------------

    public record Retention(int retentionYears, LocalDate retainUntil, boolean erasable, String reason) {
    }

    @Transactional(readOnly = true)
    public int retentionYears() {
        return firms.findById(CurrentUser.get().firmId()).orElseThrow().getRetentionYears();
    }

    public Retention retention(Client client, int retentionYears) {
        LocalDate until = client.retainUntil(retentionYears);
        String reason;
        if (client.isErased()) {
            reason = "Personal information was erased.";
        } else if (client.getStatus() != Client.Status.INACTIVE || until == null) {
            reason = "Records are kept while the client relationship is active.";
        } else if (client.isLegalHold()) {
            reason = "On legal hold.";
        } else if (until.isAfter(today())) {
            reason = "Must be kept until " + until + ".";
        } else {
            reason = null;
        }
        return new Retention(retentionYears, until, reason == null, reason);
    }

    @Transactional
    public Client setLegalHold(UUID id, boolean hold, String reason) {
        CurrentUser me = CurrentUser.get();
        if (!me.can(Permission.RETENTION_MANAGE)) {
            throw new ApiExceptions.Forbidden("Only practice managers and compliance can set a legal hold.");
        }
        Client client = requireEditable(id);
        if (hold && (reason == null || reason.isBlank())) {
            throw new ApiExceptions.BadRequest("Give a reason for the legal hold.");
        }
        client.setLegalHold(hold, hold ? reason.trim() : null);
        clients.saveAndFlush(client);
        audit.write(hold ? "LEGAL_HOLD_SET" : "LEGAL_HOLD_RELEASED", "CLIENT", client.getId(),
                (hold ? "Placed legal hold on " : "Released legal hold on ") + client.displayName(),
                hold ? Map.of("reason", reason.trim()) : null);
        return client;
    }

    /**
     * Erases a former client's personal information once the retention period has passed: the
     * record is anonymised, links to households and related parties are removed, fact finds are
     * deleted, and audit events about the client are redacted. A minimal event records that it
     * happened, by whom and when, with no personal information.
     */
    @Transactional
    public Client erase(UUID id) {
        CurrentUser me = CurrentUser.get();
        if (!me.can(Permission.CLIENT_ERASE)) {
            throw new ApiExceptions.Forbidden("Only a practice manager can erase a client's information.");
        }
        Client client = requireVisible(id);
        int years = retentionYears();
        Retention retention = retention(client, years);
        if (!retention.erasable()) {
            throw new ApiExceptions.Conflict("This client cannot be erased yet. " + retention.reason());
        }
        LocalDate endedOn = client.getRelationshipEndedOn();

        events.publishEvent(new ClientErasing(client.getId()));
        int relationshipsRemoved = relationships.deleteInvolving(client.getId());
        grants.deleteByClientId(client.getId());
        client.anonymise();
        clients.saveAndFlush(client);

        Number versionsDeleted = (Number) em.createNativeQuery("select erase_client_records(:id)")
                .setParameter("id", client.getId())
                .getSingleResult();

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("relationshipEndedOn", endedOn.toString());
        details.put("retentionYears", years);
        details.put("factFindVersionsDeleted", versionsDeleted.intValue());
        details.put("relatedPartiesRemoved", relationshipsRemoved);
        audit.write("CLIENT_ERASED", "CLIENT", client.getId(), "Erased the personal information of a former client",
                details);
        return client;
    }

    // ---- Visibility -------------------------------------------------------------------------

    public boolean canSee(CurrentUser me, Client client) {
        return !client.isRestricted()
                || me.can(Permission.CLIENT_READ_ALL_RESTRICTED)
                || me.userId().equals(client.getAdviserId())
                || grants.existsByClientIdAndUserId(client.getId(), me.userId());
    }

    private static Specification<Client> visibleTo(CurrentUser me) {
        return (root, query, cb) -> {
            if (me.can(Permission.CLIENT_READ_ALL_RESTRICTED)) {
                return cb.conjunction();
            }
            Subquery<Integer> granted = query.subquery(Integer.class);
            var g = granted.from(ClientAccessGrant.class);
            granted.select(cb.literal(1)).where(
                    cb.equal(g.get("clientId"), root.get("id")),
                    cb.equal(g.get("userId"), me.userId()));
            return cb.or(
                    cb.isFalse(root.get("restricted")),
                    cb.equal(root.get("adviserId"), me.userId()),
                    cb.exists(granted));
        };
    }

    private static Specification<Client> matching(SearchCriteria c, LocalDate erasureCutoff) {
        return (root, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            all.add(cb.isNull(root.get("erasedAt")));
            if (c.status() != null) {
                all.add(cb.equal(root.get("status"), c.status()));
            }
            if (c.adviserId() != null) {
                all.add(cb.equal(root.get("adviserId"), c.adviserId()));
            }
            if (c.kind() != null) {
                all.add(cb.equal(root.get("kind"), c.kind()));
            }
            if (erasureCutoff != null) {
                all.add(cb.equal(root.get("status"), Client.Status.INACTIVE));
                all.add(cb.isFalse(root.get("legalHold")));
                all.add(cb.lessThanOrEqualTo(root.get("relationshipEndedOn"), erasureCutoff));
            }
            if (c.query() != null && !c.query().isBlank()) {
                var name = cb.lower(concat(cb,
                        cb.coalesce(root.get("firstName"), ""), cb.coalesce(root.get("preferredName"), ""),
                        cb.coalesce(root.get("lastName"), ""), cb.coalesce(root.get("legalName"), ""),
                        cb.coalesce(root.get("tradingName"), "")));
                for (String token : c.query().trim().toLowerCase().split("\\s+")) {
                    String like = "%" + token.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
                    all.add(cb.or(
                            cb.like(name, like, '\\'),
                            cb.like(cb.lower(cb.coalesce(root.get("email"), "")), like, '\\'),
                            cb.like(cb.coalesce(root.get("idNumber"), ""), like, '\\'),
                            cb.like(cb.lower(cb.coalesce(root.get("registrationNumber"), "")), like, '\\')));
                }
            }
            if (query != null && query.getResultType() != Long.class && query.getResultType() != long.class) {
                var sortName = cb.lower(cb.coalesce(root.get("lastName"), root.get("legalName")));
                query.orderBy(cb.asc(sortName), cb.asc(cb.lower(cb.coalesce(root.get("firstName"), ""))));
            }
            return cb.and(all.toArray(Predicate[]::new));
        };
    }

    @SafeVarargs
    private static jakarta.persistence.criteria.Expression<String> concat(
            jakarta.persistence.criteria.CriteriaBuilder cb, jakarta.persistence.criteria.Expression<String>... parts) {
        jakarta.persistence.criteria.Expression<String> result = parts[0];
        for (int i = 1; i < parts.length; i++) {
            result = cb.concat(cb.concat(result, " "), parts[i]);
        }
        return result;
    }

    // ---- Duplicates -------------------------------------------------------------------------

    /**
     * A duplicate the user can see is refused with a pointer to it. A duplicate in a restricted
     * file they cannot see is let through, so the response does not reveal it, and flagged for
     * compliance instead. Returns the hidden duplicates to flag.
     */
    private List<Client> checkDuplicates(Client client, CurrentUser me) {
        List<Client> matches = new ArrayList<>();
        if (client.getIdNumber() != null) {
            matches.addAll(clients.findByIdNumber(client.getIdNumber()));
        }
        if (client.getRegistrationNumber() != null) {
            matches.addAll(clients.findByRegistrationNumber(client.getRegistrationNumber()));
        }
        List<Client> hidden = new ArrayList<>();
        for (Client other : matches) {
            if (other.getId().equals(client.getId()) || other.isErased()) {
                continue;
            }
            if (canSee(me, other)) {
                throw new ApiExceptions.Conflict(other.displayName() + " already has this "
                        + (client.isIndividual() ? "ID number." : "registration number."));
            }
            hidden.add(other);
        }
        return hidden;
    }

    private void flagHiddenDuplicates(Client client, List<Client> hidden) {
        if (hidden.isEmpty()) {
            return;
        }
        List<UUID> involved = new ArrayList<>();
        involved.add(client.getId());
        hidden.forEach(h -> involved.add(h.getId()));
        audit.write("POSSIBLE_DUPLICATE", "CLIENT", client.getId(),
                "Possible duplicate: the same identity number is on a restricted file", null, involved);
    }

    // ---- Applying input ---------------------------------------------------------------------

    private void apply(Client client, ClientInput in, CurrentUser me) {
        LocalDate today = today();
        if (client.isIndividual()) {
            applyIndividual(client, in, today);
        } else {
            applyEntity(client, in);
        }
        if (in.adviserId() != null) {
            AppUser adviser = users.findByIdAndFirmId(in.adviserId(), me.firmId())
                    .filter(AppUser::isActive)
                    .orElseThrow(() -> new ApiExceptions.BadRequest("The adviser must be an active user in your firm."));
            if (adviser.getRole() != Role.ADVISER && adviser.getRole() != Role.PRACTICE_MANAGER) {
                throw new ApiExceptions.BadRequest("The assigned adviser must have the adviser or practice manager role.");
            }
        }
        if (in.status() != null) {
            client.setStatus(in.status(), today);
        }
        client.setTaxNumber(blankToNull(in.taxNumber()));
        String email = blankToNull(in.email());
        client.setEmail(email == null ? null : email.toLowerCase());
        String mobile = blankToNull(in.mobile());
        client.setMobile(mobile == null ? null : mobile.replace(" ", ""));
        client.setAdviserId(in.adviserId());
    }

    private void applyIndividual(Client client, ClientInput in, LocalDate today) {
        if (blankToNull(in.firstName()) == null || blankToNull(in.lastName()) == null) {
            throw new ApiExceptions.BadRequest("First name and last name are required.");
        }
        String idNumber = blankToNull(in.idNumber());
        if (idNumber != null) {
            idNumber = idNumber.replace(" ", "").toUpperCase();
        }
        Client.IdType idType = idNumber == null ? null : (in.idType() == null ? Client.IdType.SA_ID : in.idType());
        String nationality = Identifiers.normaliseCountry(in.nationality());
        String passportCountry = null;
        LocalDate dob = in.dateOfBirth();

        if (idType == Client.IdType.SA_ID) {
            String problem = SaIdNumber.problem(idNumber, today).orElse(null);
            if (problem != null) {
                throw new ApiExceptions.BadRequest(problem);
            }
            LocalDate fromId = SaIdNumber.dateOfBirth(idNumber, today).orElseThrow();
            if (dob != null && !dob.equals(fromId)) {
                throw new ApiExceptions.BadRequest("Date of birth does not match the ID number (" + fromId + ").");
            }
            dob = fromId;
            if (nationality == null && idNumber.charAt(10) == '0') {
                nationality = "ZA"; // 11th digit 0: South African citizen
            }
        } else if (idType == Client.IdType.PASSPORT) {
            passportCountry = Identifiers.normaliseCountry(in.passportCountry());
            if (!Identifiers.isCountry(passportCountry)) {
                throw new ApiExceptions.BadRequest("Choose the country that issued the passport.");
            }
            if (!idNumber.matches("^[A-Z0-9]{5,20}$")) {
                throw new ApiExceptions.BadRequest("A passport number has 5 to 20 letters and digits.");
            }
            if (nationality == null) {
                nationality = passportCountry;
            }
        }
        if (nationality != null && !Identifiers.isCountry(nationality)) {
            throw new ApiExceptions.BadRequest("Nationality must be a valid country.");
        }
        if (dob != null && dob.isAfter(today)) {
            throw new ApiExceptions.BadRequest("Date of birth cannot be in the future.");
        }

        client.setTitle(blankToNull(in.title()));
        client.setFirstName(in.firstName().trim());
        client.setMiddleNames(blankToNull(in.middleNames()));
        client.setLastName(in.lastName().trim());
        client.setPreferredName(blankToNull(in.preferredName()));
        client.setIdType(idType);
        client.setIdNumber(idNumber);
        client.setDateOfBirth(dob);
        client.setNationality(nationality);
        client.setPassportCountry(passportCountry);
        client.setMaritalStatus(in.maritalStatus());
    }

    private void applyEntity(Client client, ClientInput in) {
        String legalName = blankToNull(in.legalName());
        if (legalName == null) {
            throw new ApiExceptions.BadRequest("The registered name is required.");
        }
        String country = Identifiers.normaliseCountry(in.registrationCountry());
        if (country == null) {
            country = "ZA";
        }
        if (!Identifiers.isCountry(country)) {
            throw new ApiExceptions.BadRequest("Country of registration must be a valid country.");
        }
        String number = Identifiers.normaliseRegistration(in.registrationNumber());
        String problem = Identifiers.registrationProblem(client.getKind(), number, country).orElse(null);
        if (problem != null) {
            throw new ApiExceptions.BadRequest(problem);
        }
        client.setLegalName(legalName);
        client.setTradingName(blankToNull(in.tradingName()));
        client.setRegistrationNumber(number);
        client.setRegistrationCountry(country);
        client.setTrustType(client.getKind() == Client.Kind.TRUST ? in.trustType() : null);
    }

    private List<String> grantNames(UUID clientId) {
        Set<UUID> ids = new HashSet<>();
        grants.findByClientId(clientId).forEach(g -> ids.add(g.getUserId()));
        if (ids.isEmpty()) {
            return List.of();
        }
        return users.findByFirmIdAndIdIn(CurrentUser.get().firmId(), ids).stream()
                .map(AppUser::getFullName).sorted().toList();
    }

    static LocalDate today() {
        return LocalDate.now(SA_ZONE);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static ApiExceptions.NotFound notFound() {
        return new ApiExceptions.NotFound("Client not found.");
    }
}
