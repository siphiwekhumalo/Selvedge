package za.selvedge.factfind;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** Row-level security limits every query here to the current firm. */
public interface FactFindVersionRepository extends JpaRepository<FactFindVersion, UUID> {

    List<FactFindVersion> findByFactFindIdOrderByVersionNoDesc(UUID factFindId);

    Optional<FactFindVersion> findByFactFindIdAndVersionNo(UUID factFindId, int versionNo);
}
