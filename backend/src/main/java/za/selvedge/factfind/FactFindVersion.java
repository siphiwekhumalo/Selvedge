package za.selvedge.factfind;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A completed fact find, frozen. The database refuses updates and deletes. */
@Entity
@Immutable
@Table(name = "fact_find_version")
public class FactFindVersion {

    @Id
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID firmId;

    @Column(nullable = false, updatable = false)
    private UUID factFindId;

    @Column(nullable = false, updatable = false)
    private int versionNo;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, updatable = false)
    private FactFindData data;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, updatable = false)
    private FactFindCalculator.Summary summary;

    @Column(nullable = false, updatable = false)
    private String calculatorVersion;

    private String note;

    @Column(nullable = false, updatable = false)
    private Instant completedAt;

    @Column(nullable = false, updatable = false)
    private UUID completedBy;

    protected FactFindVersion() {
    }

    FactFindVersion(FactFind draft, int versionNo, FactFindCalculator.Summary summary, String note, UUID by) {
        this.id = UUID.randomUUID();
        this.firmId = draft.getFirmId();
        this.factFindId = draft.getId();
        this.versionNo = versionNo;
        this.data = draft.getData();
        this.summary = summary;
        this.calculatorVersion = FactFindCalculator.VERSION;
        this.note = note;
        this.completedAt = Instant.now();
        this.completedBy = by;
    }

    public UUID getId() { return id; }
    public UUID getFactFindId() { return factFindId; }
    public int getVersionNo() { return versionNo; }
    public FactFindData getData() { return data; }
    public FactFindCalculator.Summary getSummary() { return summary; }
    public String getCalculatorVersion() { return calculatorVersion; }
    public String getNote() { return note; }
    public Instant getCompletedAt() { return completedAt; }
    public UUID getCompletedBy() { return completedBy; }
}
