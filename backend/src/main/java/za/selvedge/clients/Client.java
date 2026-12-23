package za.selvedge.clients;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * A client of the firm: a natural person, a trust or a company. Kind is fixed at creation.
 * Individuals have names and an identity document; trusts and companies have a legal name and a
 * registration number, and their trustees, directors and owners are linked as related parties.
 */
@Entity
@Table(name = "client")
public class Client {

    public enum Kind { INDIVIDUAL, TRUST, COMPANY }

    public enum Status { PROSPECT, ACTIVE, INACTIVE }

    public enum IdType { SA_ID, PASSPORT }

    public enum TrustType { INTER_VIVOS, TESTAMENTARY, BEWIND, OTHER }

    public enum MaritalStatus {
        SINGLE, MARRIED_COP, MARRIED_ANC, MARRIED_ANC_ACCRUAL, CUSTOMARY, LIFE_PARTNER, DIVORCED, WIDOWED
    }

    @Id
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID firmId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Kind kind = Kind.INDIVIDUAL;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.PROSPECT;

    // Individuals
    private String title;
    private String firstName;
    private String middleNames;
    private String lastName;
    private String preferredName;
    @Enumerated(EnumType.STRING)
    private IdType idType;
    private String idNumber;
    private LocalDate dateOfBirth;
    private String nationality;
    private String passportCountry;
    @Enumerated(EnumType.STRING)
    private MaritalStatus maritalStatus;

    // Trusts and companies
    private String legalName;
    private String tradingName;
    private String registrationNumber;
    private String registrationCountry;
    @Enumerated(EnumType.STRING)
    private TrustType trustType;

    // Everyone
    private String taxNumber;
    private String email;
    private String mobile;
    private UUID adviserId;

    @Column(nullable = false)
    private boolean restricted;

    // Retention (POPIA)
    private LocalDate relationshipEndedOn;
    @Column(nullable = false)
    private boolean legalHold;
    private String legalHoldReason;
    private Instant erasedAt;

    @Version
    private long version;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected Client() {
    }

    public Client(UUID firmId, Kind kind) {
        this.id = UUID.randomUUID();
        this.firmId = firmId;
        this.kind = kind;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public boolean isIndividual() {
        return kind == Kind.INDIVIDUAL;
    }

    public boolean isErased() {
        return erasedAt != null;
    }

    public String displayName() {
        if (!isIndividual()) {
            return legalName;
        }
        String first = preferredName != null && !preferredName.isBlank() ? preferredName : firstName;
        return first + " " + lastName;
    }

    /** Values that matter for the audit trail, keyed by API field name. Nulls are dropped by the diff. */
    public Map<String, Object> auditSnapshot() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("status", name(status));
        m.put("title", title);
        m.put("firstName", firstName);
        m.put("middleNames", middleNames);
        m.put("lastName", lastName);
        m.put("preferredName", preferredName);
        m.put("idType", name(idType));
        m.put("idNumber", idNumber);
        m.put("dateOfBirth", dateOfBirth == null ? null : dateOfBirth.toString());
        m.put("nationality", nationality);
        m.put("passportCountry", passportCountry);
        m.put("maritalStatus", name(maritalStatus));
        m.put("legalName", legalName);
        m.put("tradingName", tradingName);
        m.put("registrationNumber", registrationNumber);
        m.put("registrationCountry", registrationCountry);
        m.put("trustType", name(trustType));
        m.put("taxNumber", taxNumber);
        m.put("email", email);
        m.put("mobile", mobile);
        m.put("adviserId", adviserId == null ? null : adviserId.toString());
        return m;
    }

    private static String name(Enum<?> e) {
        return e == null ? null : e.name();
    }

    void touch() {
        this.updatedAt = Instant.now();
    }

    /** Replaces every personal detail with a placeholder. The row stays so references remain valid. */
    void anonymise() {
        if (isIndividual()) {
            this.firstName = "Erased";
            this.lastName = "client";
        } else {
            this.legalName = "Erased " + kind.name().toLowerCase();
        }
        this.title = null;
        this.middleNames = null;
        this.preferredName = null;
        this.idType = null;
        this.idNumber = null;
        this.dateOfBirth = null;
        this.nationality = null;
        this.passportCountry = null;
        this.maritalStatus = null;
        this.tradingName = null;
        this.registrationNumber = null;
        this.registrationCountry = null;
        this.trustType = null;
        this.taxNumber = null;
        this.email = null;
        this.mobile = null;
        this.restricted = false;
        this.legalHoldReason = null;
        this.erasedAt = Instant.now();
        touch();
    }

    public UUID getId() { return id; }
    public UUID getFirmId() { return firmId; }
    public Kind getKind() { return kind; }
    public Status getStatus() { return status; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }
    public String getMiddleNames() { return middleNames; }
    public void setMiddleNames(String middleNames) { this.middleNames = middleNames; }
    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }
    public String getPreferredName() { return preferredName; }
    public void setPreferredName(String preferredName) { this.preferredName = preferredName; }
    public IdType getIdType() { return idType; }
    public void setIdType(IdType idType) { this.idType = idType; }
    public String getIdNumber() { return idNumber; }
    public void setIdNumber(String idNumber) { this.idNumber = idNumber; }
    public LocalDate getDateOfBirth() { return dateOfBirth; }
    public void setDateOfBirth(LocalDate dateOfBirth) { this.dateOfBirth = dateOfBirth; }
    public String getNationality() { return nationality; }
    public void setNationality(String nationality) { this.nationality = nationality; }
    public String getPassportCountry() { return passportCountry; }
    public void setPassportCountry(String passportCountry) { this.passportCountry = passportCountry; }
    public MaritalStatus getMaritalStatus() { return maritalStatus; }
    public void setMaritalStatus(MaritalStatus maritalStatus) { this.maritalStatus = maritalStatus; }
    public String getLegalName() { return legalName; }
    public void setLegalName(String legalName) { this.legalName = legalName; }
    public String getTradingName() { return tradingName; }
    public void setTradingName(String tradingName) { this.tradingName = tradingName; }
    public String getRegistrationNumber() { return registrationNumber; }
    public void setRegistrationNumber(String registrationNumber) { this.registrationNumber = registrationNumber; }
    public String getRegistrationCountry() { return registrationCountry; }
    public void setRegistrationCountry(String registrationCountry) { this.registrationCountry = registrationCountry; }
    public TrustType getTrustType() { return trustType; }
    public void setTrustType(TrustType trustType) { this.trustType = trustType; }
    public String getTaxNumber() { return taxNumber; }
    public void setTaxNumber(String taxNumber) { this.taxNumber = taxNumber; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getMobile() { return mobile; }
    public void setMobile(String mobile) { this.mobile = mobile; }
    public UUID getAdviserId() { return adviserId; }
    public void setAdviserId(UUID adviserId) { this.adviserId = adviserId; }
    public boolean isRestricted() { return restricted; }
    public void setRestricted(boolean restricted) { this.restricted = restricted; }
    public LocalDate getRelationshipEndedOn() { return relationshipEndedOn; }
    public boolean isLegalHold() { return legalHold; }
    public String getLegalHoldReason() { return legalHoldReason; }
    public Instant getErasedAt() { return erasedAt; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    /** Changing to Inactive starts the retention clock; becoming a client again stops it. */
    public void setStatus(Status status, LocalDate today) {
        if (status == Status.INACTIVE && this.status != Status.INACTIVE) {
            this.relationshipEndedOn = today;
        } else if (status != Status.INACTIVE) {
            this.relationshipEndedOn = null;
        }
        this.status = status;
    }

    void setLegalHold(boolean hold, String reason) {
        this.legalHold = hold;
        this.legalHoldReason = hold ? reason : null;
        touch();
    }

    /** The date until which records must be kept, or null if the relationship has not ended. */
    public LocalDate retainUntil(int retentionYears) {
        return relationshipEndedOn == null ? null : relationshipEndedOn.plusYears(retentionYears);
    }
}
