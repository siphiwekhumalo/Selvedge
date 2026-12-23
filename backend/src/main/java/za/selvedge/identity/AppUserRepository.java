package za.selvedge.identity;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/**
 * Row-level security limits these queries to the current firm; the explicit firm arguments are a
 * second line of defence. Sign-in does not use this repository: see auth_find_user().
 */
public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

    /** Within the current firm only. Emails are unique across all firms; the database enforces that. */
    @Query("select u from AppUser u where lower(u.email) = lower(?1)")
    Optional<AppUser> findByEmail(String email);

    Optional<AppUser> findByIdAndFirmId(UUID id, UUID firmId);

    List<AppUser> findByFirmIdOrderByFullName(UUID firmId);

    List<AppUser> findByFirmIdAndIdIn(UUID firmId, Collection<UUID> ids);
}
