package za.selvedge.platform.audit;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Immutable
@Table(name = "audit_event")
public class AuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private UUID firmId;

    @Column(nullable = false, updatable = false)
    private Instant occurredAt;

    private UUID actorUserId;

    private String actorName;

    @Column(nullable = false)
    private String action;

    @Column(nullable = false)
    private String entityType;

    private String entityId;

    @Column(nullable = false)
    private String summary;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> changes;

    /** Clients this event concerns. Used to hide it from people who cannot open those files. */
    @Column(nullable = false)
    private UUID[] clientIds;

    protected AuditEvent() {
    }

    AuditEvent(UUID firmId, UUID actorUserId, String actorName, String action, String entityType,
               String entityId, String summary, Map<String, Object> changes, UUID[] clientIds) {
        this.firmId = firmId;
        this.occurredAt = Instant.now();
        this.actorUserId = actorUserId;
        this.actorName = actorName;
        this.action = action;
        this.entityType = entityType;
        this.entityId = entityId;
        this.summary = summary;
        this.changes = changes;
        this.clientIds = clientIds;
    }

    public Long getId() {
        return id;
    }

    public UUID getFirmId() {
        return firmId;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public UUID getActorUserId() {
        return actorUserId;
    }

    public String getActorName() {
        return actorName;
    }

    public String getAction() {
        return action;
    }

    public String getEntityType() {
        return entityType;
    }

    public String getEntityId() {
        return entityId;
    }

    public String getSummary() {
        return summary;
    }

    public Map<String, Object> getChanges() {
        return changes;
    }
}
