package za.selvedge.clients;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import za.selvedge.clients.ClientRelationship.Role;
import za.selvedge.platform.audit.AuditService;
import za.selvedge.platform.security.CurrentUser;
import za.selvedge.platform.web.ApiExceptions;

/**
 * Trustees, beneficiaries, directors, shareholders and other parties linked to a trust or company.
 * Parties in restricted files the user cannot open are left out entirely, not masked.
 */
@Service
public class RelatedPartyService {

    static final Set<Role> TRUST_ROLES = EnumSet.of(Role.TRUSTEE, Role.BENEFICIARY, Role.FOUNDER,
            Role.BENEFICIAL_OWNER, Role.AUTHORISED_SIGNATORY);
    static final Set<Role> COMPANY_ROLES = EnumSet.of(Role.DIRECTOR, Role.SHAREHOLDER, Role.MEMBER,
            Role.BENEFICIAL_OWNER, Role.AUTHORISED_SIGNATORY);
    static final Set<Role> OWNERSHIP_ROLES = EnumSet.of(Role.SHAREHOLDER, Role.MEMBER, Role.BENEFICIAL_OWNER);

    private final ClientRelationshipRepository relationships;
    private final ClientRepository clients;
    private final ClientService clientService;
    private final AuditService audit;

    public RelatedPartyService(ClientRelationshipRepository relationships, ClientRepository clients,
                               ClientService clientService, AuditService audit) {
        this.relationships = relationships;
        this.clients = clients;
        this.clientService = clientService;
        this.audit = audit;
    }

    /** One link, seen from the client being viewed: {@code other} is the party at the far end. */
    public record RelatedPartyView(UUID id, Role role, BigDecimal ownershipPercent, UUID otherClientId,
                                   String otherDisplayName, Client.Kind otherKind) {
    }

    /** For a trust or company, its parties; for an individual, the entities they play a role in. */
    @Transactional(readOnly = true)
    public List<RelatedPartyView> list(UUID clientId) {
        Client client = clientService.requireVisible(clientId);
        boolean entity = !client.isIndividual();
        List<ClientRelationship> links = entity
                ? relationships.findByEntityClientIdOrderByRoleAscCreatedAtAsc(clientId)
                : relationships.findByRelatedClientIdOrderByRoleAscCreatedAtAsc(clientId);
        Map<UUID, Client> others = clients.findByIdIn(links.stream()
                        .map(l -> entity ? l.getRelatedClientId() : l.getEntityClientId()).toList())
                .stream().collect(Collectors.toMap(Client::getId, Function.identity()));
        CurrentUser me = CurrentUser.get();
        return links.stream()
                .map(l -> {
                    Client other = others.get(entity ? l.getRelatedClientId() : l.getEntityClientId());
                    if (other == null || !clientService.canSee(me, other)) {
                        return null;
                    }
                    return new RelatedPartyView(l.getId(), l.getRole(), l.getOwnershipPercent(), other.getId(),
                            other.displayName(), other.getKind());
                })
                .filter(v -> v != null)
                .toList();
    }

    @Transactional
    public RelatedPartyView add(UUID entityId, UUID relatedId, Role role, BigDecimal ownershipPercent) {
        CurrentUser me = CurrentUser.get();
        Client entity = clientService.requireEditable(entityId);
        if (entity.isIndividual()) {
            throw new ApiExceptions.BadRequest("Related parties belong to a trust or company.");
        }
        Set<Role> allowed = entity.getKind() == Client.Kind.TRUST ? TRUST_ROLES : COMPANY_ROLES;
        if (!allowed.contains(role)) {
            throw new ApiExceptions.BadRequest("That role does not apply to a " + entity.getKind().name().toLowerCase() + ".");
        }
        if (ownershipPercent != null && !OWNERSHIP_ROLES.contains(role)) {
            throw new ApiExceptions.BadRequest("Ownership only applies to shareholders, members and beneficial owners.");
        }
        Client related = clientService.requireEditable(relatedId);
        if (related.getId().equals(entity.getId())) {
            throw new ApiExceptions.BadRequest("A client cannot be related to itself.");
        }
        if (relationships.existsByEntityClientIdAndRelatedClientIdAndRole(entityId, relatedId, role)) {
            throw new ApiExceptions.Conflict(related.displayName() + " is already recorded in this role.");
        }
        ClientRelationship link = relationships.save(
                new ClientRelationship(me.firmId(), entityId, relatedId, role, ownershipPercent));
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("party", related.displayName());
        details.put("role", role.name());
        if (ownershipPercent != null) {
            details.put("ownershipPercent", ownershipPercent);
        }
        audit.write("RELATED_PARTY_ADDED", "CLIENT", entityId,
                "Added " + related.displayName() + " to " + entity.displayName(), details, List.of(relatedId));
        return new RelatedPartyView(link.getId(), role, ownershipPercent, related.getId(), related.displayName(),
                related.getKind());
    }

    @Transactional
    public void remove(UUID entityId, UUID relationshipId) {
        Client entity = clientService.requireEditable(entityId);
        ClientRelationship link = relationships.findById(relationshipId)
                .filter(l -> l.getEntityClientId().equals(entityId))
                .orElseThrow(() -> new ApiExceptions.NotFound("Related party not found."));
        Client related = clientService.requireVisible(link.getRelatedClientId());
        relationships.delete(link);
        audit.write("RELATED_PARTY_REMOVED", "CLIENT", entityId,
                "Removed " + related.displayName() + " from " + entity.displayName(),
                Map.of("party", related.displayName(), "role", link.getRole().name()), List.of(related.getId()));
    }
}
