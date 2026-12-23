package za.selvedge.clients;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import java.math.BigDecimal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import za.selvedge.identity.AppUser;
import za.selvedge.identity.AppUserRepository;
import za.selvedge.platform.audit.AuditController.AuditEventView;
import za.selvedge.platform.audit.AuditService;
import za.selvedge.platform.security.CurrentUser;
import za.selvedge.platform.web.PageResponse;

@RestController
@RequestMapping("/api/clients")
public class ClientController {

    private final ClientService service;
    private final RelatedPartyService relatedParties;
    private final AppUserRepository users;
    private final AuditService audit;

    public ClientController(ClientService service, RelatedPartyService relatedParties, AppUserRepository users,
                            AuditService audit) {
        this.service = service;
        this.relatedParties = relatedParties;
        this.users = users;
        this.audit = audit;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('CLIENT_READ')")
    public PageResponse<ClientSummary> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Client.Status status,
            @RequestParam(required = false) UUID adviserId,
            @RequestParam(required = false) Client.Kind kind,
            @RequestParam(defaultValue = "false") boolean dueForErasure,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        var result = service.search(new ClientService.SearchCriteria(q, status, adviserId, kind, dueForErasure),
                PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100)));
        Map<UUID, String> names = userNames();
        return PageResponse.of(result.map(c -> ClientSummary.of(c, names)));
    }

    /**
     * The same search with the criteria in the body. The web app uses this, because search text
     * can be an ID number, and personal numbers must not appear in URLs or access logs.
     */
    @PostMapping("/search")
    @PreAuthorize("hasAuthority('CLIENT_READ')")
    public PageResponse<ClientSummary> searchByBody(@RequestBody SearchRequest request,
                                                    @RequestParam(defaultValue = "0") int page,
                                                    @RequestParam(defaultValue = "25") int size) {
        return search(request.q(), request.status(), request.adviserId(), request.kind(),
                Boolean.TRUE.equals(request.dueForErasure()), page, size);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('CLIENT_READ')")
    public ClientDetail get(@PathVariable UUID id) {
        return detail(service.open(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CLIENT_WRITE')")
    public ClientDetail create(@Valid @RequestBody ClientInput input) {
        return detail(service.create(input));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('CLIENT_WRITE')")
    public ClientDetail update(@PathVariable UUID id, @Valid @RequestBody ClientInput input) {
        return detail(service.update(id, input));
    }

    @PutMapping("/{id}/access")
    @PreAuthorize("hasAuthority('CLIENT_RESTRICT')")
    public ClientDetail setAccess(@PathVariable UUID id, @Valid @RequestBody AccessRequest request) {
        return detail(service.setAccess(id, request.restricted(), request.userIds()));
    }

    @PutMapping("/{id}/legal-hold")
    @PreAuthorize("hasAuthority('RETENTION_MANAGE')")
    public ClientDetail setLegalHold(@PathVariable UUID id, @Valid @RequestBody LegalHoldRequest request) {
        return detail(service.setLegalHold(id, request.hold(), request.reason()));
    }

    @PostMapping("/{id}/erase")
    @PreAuthorize("hasAuthority('CLIENT_ERASE')")
    public ClientDetail erase(@PathVariable UUID id) {
        return detail(service.erase(id));
    }

    @GetMapping("/{id}/related-parties")
    @PreAuthorize("hasAuthority('CLIENT_READ')")
    public List<RelatedPartyService.RelatedPartyView> relatedParties(@PathVariable UUID id) {
        return relatedParties.list(id);
    }

    @PostMapping("/{id}/related-parties")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CLIENT_WRITE')")
    public RelatedPartyService.RelatedPartyView addRelatedParty(@PathVariable UUID id,
                                                               @Valid @RequestBody RelatedPartyRequest request) {
        return relatedParties.add(id, request.relatedClientId(), request.role(), request.ownershipPercent());
    }

    @DeleteMapping("/{id}/related-parties/{relationshipId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('CLIENT_WRITE')")
    public void removeRelatedParty(@PathVariable UUID id, @PathVariable UUID relationshipId) {
        relatedParties.remove(id, relationshipId);
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("hasAuthority('CLIENT_READ')")
    public PageResponse<AuditEventView> history(@PathVariable UUID id,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "50") int size) {
        service.requireVisible(id);
        return PageResponse.of(audit.search("CLIENT", id.toString(),
                PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 200))).map(AuditEventView::of));
    }

    private ClientDetail detail(Client c) {
        Map<UUID, String> names = userNames();
        List<AccessGrantView> access = c.isRestricted()
                ? service.grantsFor(c.getId()).stream()
                    .map(g -> new AccessGrantView(g.getUserId(), names.get(g.getUserId()), g.getGrantedAt()))
                    .toList()
                : List.of();
        return ClientDetail.of(c, names, access, service.retention(c, service.retentionYears()));
    }

    private Map<UUID, String> userNames() {
        return users.findByFirmIdOrderByFullName(CurrentUser.get().firmId()).stream()
                .collect(Collectors.toMap(AppUser::getId, AppUser::getFullName, (a, b) -> a));
    }

    // -----------------------------------------------------------------------------------------

    public record SearchRequest(String q, Client.Status status, UUID adviserId, Client.Kind kind,
                                Boolean dueForErasure) {
    }

    public record AccessRequest(@NotNull Boolean restricted, Set<UUID> userIds) {
    }

    public record LegalHoldRequest(@NotNull Boolean hold, @Size(max = 500) String reason) {
    }

    public record RelatedPartyRequest(@NotNull UUID relatedClientId, @NotNull ClientRelationship.Role role,
                                      @DecimalMin("0.01") @DecimalMax("100") BigDecimal ownershipPercent) {
    }

    public record AccessGrantView(UUID userId, String fullName, Instant grantedAt) {
    }

    public record ClientSummary(UUID id, Client.Kind kind, String displayName, String firstName, String lastName,
                                String legalName, String registrationNumber, Client.Status status,
                                LocalDate dateOfBirth, String email, String mobile, UUID adviserId,
                                String adviserName, boolean restricted, boolean legalHold,
                                LocalDate relationshipEndedOn) {
        static ClientSummary of(Client c, Map<UUID, String> names) {
            return new ClientSummary(c.getId(), c.getKind(), c.displayName(), c.getFirstName(), c.getLastName(),
                    c.getLegalName(), c.getRegistrationNumber(), c.getStatus(), c.getDateOfBirth(), c.getEmail(),
                    c.getMobile(), c.getAdviserId(), lookup(names, c.getAdviserId()), c.isRestricted(),
                    c.isLegalHold(), c.getRelationshipEndedOn());
        }
    }

    public record RetentionView(int retentionYears, LocalDate relationshipEndedOn, LocalDate retainUntil,
                                boolean erasable, String reason, boolean legalHold, String legalHoldReason,
                                Instant erasedAt) {
    }

    public record ClientDetail(UUID id, Client.Kind kind, String displayName, Client.Status status, String title,
                               String firstName, String middleNames, String lastName, String preferredName,
                               Client.IdType idType, String idNumber, LocalDate dateOfBirth, String nationality,
                               String passportCountry, String legalName, String tradingName,
                               String registrationNumber, String registrationCountry, Client.TrustType trustType,
                               String taxNumber, String email, String mobile, Client.MaritalStatus maritalStatus,
                               UUID adviserId, String adviserName, boolean restricted, List<AccessGrantView> access,
                               RetentionView retention, long version, Instant createdAt, Instant updatedAt) {
        static ClientDetail of(Client c, Map<UUID, String> names, List<AccessGrantView> access,
                               ClientService.Retention r) {
            return new ClientDetail(c.getId(), c.getKind(), c.displayName(), c.getStatus(), c.getTitle(),
                    c.getFirstName(), c.getMiddleNames(), c.getLastName(), c.getPreferredName(), c.getIdType(),
                    c.getIdNumber(), c.getDateOfBirth(), c.getNationality(), c.getPassportCountry(),
                    c.getLegalName(), c.getTradingName(), c.getRegistrationNumber(), c.getRegistrationCountry(),
                    c.getTrustType(), c.getTaxNumber(), c.getEmail(), c.getMobile(), c.getMaritalStatus(),
                    c.getAdviserId(), lookup(names, c.getAdviserId()), c.isRestricted(), access,
                    new RetentionView(r.retentionYears(), c.getRelationshipEndedOn(), r.retainUntil(), r.erasable(),
                            r.reason(), c.isLegalHold(), c.getLegalHoldReason(), c.getErasedAt()),
                    c.getVersion(), c.getCreatedAt(), c.getUpdatedAt());
        }
    }

    private static String lookup(Map<UUID, String> names, UUID id) {
        return id == null ? null : names.get(id);
    }
}
