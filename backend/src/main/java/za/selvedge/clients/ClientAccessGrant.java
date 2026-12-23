package za.selvedge.clients;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

/** Permission for one user to open one restricted client file. */
@Entity
@IdClass(ClientAccessGrant.Key.class)
@Table(name = "client_access_grant")
public class ClientAccessGrant {

    @Id
    private UUID clientId;

    @Id
    private UUID userId;

    @Column(nullable = false, updatable = false)
    private UUID firmId;

    @Column(nullable = false, updatable = false)
    private UUID grantedBy;

    @Column(nullable = false, updatable = false)
    private Instant grantedAt;

    protected ClientAccessGrant() {
    }

    public ClientAccessGrant(UUID clientId, UUID userId, UUID firmId, UUID grantedBy) {
        this.clientId = clientId;
        this.userId = userId;
        this.firmId = firmId;
        this.grantedBy = grantedBy;
        this.grantedAt = Instant.now();
    }

    public UUID getClientId() { return clientId; }
    public UUID getUserId() { return userId; }
    public UUID getGrantedBy() { return grantedBy; }
    public Instant getGrantedAt() { return grantedAt; }

    public static class Key implements Serializable {
        private UUID clientId;
        private UUID userId;

        public Key() {
        }

        public Key(UUID clientId, UUID userId) {
            this.clientId = clientId;
            this.userId = userId;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && java.util.Objects.equals(clientId, k.clientId)
                    && java.util.Objects.equals(userId, k.userId);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(clientId, userId);
        }
    }
}
