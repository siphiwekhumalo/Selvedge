package za.selvedge.households;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Clients who are advised together, such as spouses and their dependants. */
@Entity
@Table(name = "household")
public class Household {

    @Id
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID firmId;

    @Column(nullable = false)
    private String name;

    /** Bumped on every change, including membership changes, for stale-edit detection. */
    @Column(nullable = false)
    private long version;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected Household() {
    }

    public Household(UUID firmId, String name) {
        this.id = UUID.randomUUID();
        this.firmId = firmId;
        this.name = name;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getFirmId() { return firmId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public long getVersion() { return version; }
    public void bumpVersion() { this.version++; }
    public Instant getCreatedAt() { return createdAt; }
}
