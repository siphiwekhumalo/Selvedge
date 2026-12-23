package za.selvedge.identity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import za.selvedge.platform.security.CurrentUser;
import za.selvedge.platform.security.Role;

@Entity
@Table(name = "app_user")
public class AppUser {

    @Id
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID firmId;

    @Column(nullable = false)
    private String email;

    @Column(nullable = false)
    private String fullName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Column(nullable = false)
    private String passwordHash;

    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false, updatable = false, insertable = false)
    private Instant createdAt;

    private Instant lastLoginAt;

    protected AppUser() {
    }

    public AppUser(UUID firmId, String email, String fullName, Role role, String passwordHash) {
        this.id = UUID.randomUUID();
        this.firmId = firmId;
        this.email = email.trim().toLowerCase();
        this.fullName = fullName.trim();
        this.role = role;
        this.passwordHash = passwordHash;
    }

    public CurrentUser toCurrentUser() {
        return new CurrentUser(id, firmId, email, fullName, role);
    }

    public void recordLogin() {
        this.lastLoginAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getFirmId() {
        return firmId;
    }

    public String getEmail() {
        return email;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName.trim();
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }
}
