package za.selvedge.factfind;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** Row-level security limits every query here to the current firm. */
public interface FactFindRepository extends JpaRepository<FactFind, UUID> {

    Optional<FactFind> findByClientId(UUID clientId);
}
