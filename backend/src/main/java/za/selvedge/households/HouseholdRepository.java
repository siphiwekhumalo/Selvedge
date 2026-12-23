package za.selvedge.households;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** Row-level security limits every query here to the current firm. */
public interface HouseholdRepository extends JpaRepository<Household, UUID> {

    List<Household> findAllByOrderByNameAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from Household h where h.id = ?1")
    Optional<Household> lockById(UUID id);
}
