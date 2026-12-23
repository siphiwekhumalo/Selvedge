package za.selvedge.clients;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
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
    private final AppUserRepository users;
    private final AuditService audit;

    public ClientController(ClientService service, AppUserRepository users, AuditService audit) {
        this.service = service;
        this.users = users;
        this.audit = audit;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('CLIENT_READ')")
    public PageResponse<ClientSummary> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Client.Status status,
            @RequestParam(required = false) UUID adviserId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        var result = service.search(new ClientService.SearchCriteria(q, status, adviserId),
                PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100)));
        Map<UUID, String> names = userNames();
        return PageResponse.of(result.map(c -> ClientSummary.of(c, names)));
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
        return ClientDetail.of(c, names, access);
    }

    private Map<UUID, String> userNames() {
        return users.findByFirmIdOrderByFullName(CurrentUser.get().firmId()).stream()
                .collect(Collectors.toMap(AppUser::getId, AppUser::getFullName, (a, b) -> a));
    }

    // -----------------------------------------------------------------------------------------

    public record AccessRequest(@NotNull Boolean restricted, Set<UUID> userIds) {
    }

    public record AccessGrantView(UUID userId, String fullName, Instant grantedAt) {
    }

    public record ClientSummary(UUID id, String displayName, String firstName, String lastName, Client.Status status,
                                LocalDate dateOfBirth, String email, String mobile, UUID adviserId,
                                String adviserName, boolean restricted) {
        static ClientSummary of(Client c, Map<UUID, String> names) {
            return new ClientSummary(c.getId(), c.displayName(), c.getFirstName(), c.getLastName(), c.getStatus(),
                    c.getDateOfBirth(), c.getEmail(), c.getMobile(), c.getAdviserId(),
                    lookup(names, c.getAdviserId()), c.isRestricted());
        }
    }

    public record ClientDetail(UUID id, String displayName, Client.Status status, String title, String firstName,
                               String middleNames, String lastName, String preferredName, Client.IdType idType,
                               String idNumber, LocalDate dateOfBirth, String taxNumber, String email, String mobile,
                               Client.MaritalStatus maritalStatus, UUID adviserId, String adviserName,
                               boolean restricted, List<AccessGrantView> access, long version, Instant createdAt,
                               Instant updatedAt) {
        static ClientDetail of(Client c, Map<UUID, String> names, List<AccessGrantView> access) {
            return new ClientDetail(c.getId(), c.displayName(), c.getStatus(), c.getTitle(), c.getFirstName(),
                    c.getMiddleNames(), c.getLastName(), c.getPreferredName(), c.getIdType(), c.getIdNumber(),
                    c.getDateOfBirth(), c.getTaxNumber(), c.getEmail(), c.getMobile(), c.getMaritalStatus(),
                    c.getAdviserId(), lookup(names, c.getAdviserId()), c.isRestricted(), access, c.getVersion(),
                    c.getCreatedAt(), c.getUpdatedAt());
        }
    }

    private static String lookup(Map<UUID, String> names, UUID id) {
        return id == null ? null : names.get(id);
    }
}
