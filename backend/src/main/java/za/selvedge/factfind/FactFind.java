package za.selvedge.factfind;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** The living draft of a client's fact find. */
@Entity
@Table(name = "fact_find")
public class FactFind {

    @Id
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID firmId;

    @Column(nullable = false, updatable = false)
    private UUID clientId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private FactFindData data;

    @Column(nullable = false)
    private int latestVersionNo;

    @Column(nullable = false)
    private boolean changedSinceVersion = true;

    @Version
    private long lockVersion;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    private UUID updatedBy;

    protected FactFind() {
    }

    public FactFind(UUID firmId, UUID clientId, FactFindData data, UUID by) {
        this.id = UUID.randomUUID();
        this.firmId = firmId;
        this.clientId = clientId;
        this.data = data;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
        this.updatedBy = by;
    }

    void edit(FactFindData newData, UUID by) {
        this.data = newData;
        this.changedSinceVersion = true;
        this.updatedAt = Instant.now();
        this.updatedBy = by;
    }

    int nextVersion() {
        this.latestVersionNo++;
        this.changedSinceVersion = false;
        return latestVersionNo;
    }

    public UUID getId() { return id; }
    public UUID getFirmId() { return firmId; }
    public UUID getClientId() { return clientId; }
    public FactFindData getData() { return data; }
    public int getLatestVersionNo() { return latestVersionNo; }
    public boolean isChangedSinceVersion() { return changedSinceVersion; }
    public long getLockVersion() { return lockVersion; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public UUID getUpdatedBy() { return updatedBy; }
}
