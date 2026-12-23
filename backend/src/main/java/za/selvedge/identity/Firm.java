package za.selvedge.identity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "firm")
public class Firm {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String name;

    private String fspNumber;

    /** Years client records are kept after the relationship ends. FAIS and FICA require at least five. */
    @Column(nullable = false)
    private int retentionYears = 5;

    @Column(nullable = false, updatable = false, insertable = false)
    private Instant createdAt;

    protected Firm() {
    }

    public Firm(String name, String fspNumber) {
        this.id = UUID.randomUUID();
        this.name = name;
        this.fspNumber = fspNumber;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getFspNumber() {
        return fspNumber;
    }

    public int getRetentionYears() {
        return retentionYears;
    }
}
