package za.selvedge.identity;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** app_user is not under row-level security, so every query here takes the firm explicitly. */
public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

    @Query("select u from AppUser u where lower(u.email) = lower(?1)")
    Optional<AppUser> findByEmail(String email);

    Optional<AppUser> findByIdAndFirmId(UUID id, UUID firmId);

    List<AppUser> findByFirmIdOrderByFullName(UUID firmId);

    List<AppUser> findByFirmIdAndIdIn(UUID firmId, Collection<UUID> ids);
}
