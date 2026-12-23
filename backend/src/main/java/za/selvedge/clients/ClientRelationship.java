package za.selvedge.clients;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Links a trust or company to a person or entity that plays a role in it: a trustee, beneficiary,
 * director, shareholder and so on. FICA requires the firm to identify these related parties.
 */
@Entity
@Table(name = "client_relationship")
public class ClientRelationship {

    public enum Role {
        TRUSTEE, BENEFICIARY, FOUNDER, DIRECTOR, SHAREHOLDER, MEMBER, BENEFICIAL_OWNER, AUTHORISED_SIGNATORY
    }

    @Id
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID firmId;

    @Column(nullable = false, updatable = false)
    private UUID entityClientId;

    @Column(nullable = false, updatable = false)
    private UUID relatedClientId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Role role;

    @Column(updatable = false)
    private BigDecimal ownershipPercent;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected ClientRelationship() {
    }

    public ClientRelationship(UUID firmId, UUID entityClientId, UUID relatedClientId, Role role,
                              BigDecimal ownershipPercent) {
        this.id = UUID.randomUUID();
        this.firmId = firmId;
        this.entityClientId = entityClientId;
        this.relatedClientId = relatedClientId;
        this.role = role;
        this.ownershipPercent = ownershipPercent;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getEntityClientId() { return entityClientId; }
    public UUID getRelatedClientId() { return relatedClientId; }
    public Role getRole() { return role; }
    public BigDecimal getOwnershipPercent() { return ownershipPercent; }
    public Instant getCreatedAt() { return createdAt; }
}
