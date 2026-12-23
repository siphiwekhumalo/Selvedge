package za.selvedge.households;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

@Entity
@IdClass(HouseholdMember.Key.class)
@Table(name = "household_member")
public class HouseholdMember {

    public enum Relationship { PRIMARY, SPOUSE, LIFE_PARTNER, DEPENDANT, OTHER }

    @Id
    private UUID householdId;

    @Id
    private UUID clientId;

    @Column(nullable = false, updatable = false)
    private UUID firmId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Relationship relationship;

    protected HouseholdMember() {
    }

    public HouseholdMember(UUID householdId, UUID clientId, UUID firmId, Relationship relationship) {
        this.householdId = householdId;
        this.clientId = clientId;
        this.firmId = firmId;
        this.relationship = relationship;
    }

    public UUID getHouseholdId() { return householdId; }
    public UUID getClientId() { return clientId; }
    public Relationship getRelationship() { return relationship; }
    public void setRelationship(Relationship relationship) { this.relationship = relationship; }

    public static class Key implements Serializable {
        private UUID householdId;
        private UUID clientId;

        public Key() {
        }

        public Key(UUID householdId, UUID clientId) {
            this.householdId = householdId;
            this.clientId = clientId;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && Objects.equals(householdId, k.householdId)
                    && Objects.equals(clientId, k.clientId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(householdId, clientId);
        }
    }
}
