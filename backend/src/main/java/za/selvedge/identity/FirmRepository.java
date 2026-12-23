package za.selvedge.identity;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface FirmRepository extends JpaRepository<Firm, UUID> {

    /** Whether any firm exists at all, across firms. Used only to decide whether to seed demo data. */
    @Query(value = "select any_firm_exists()", nativeQuery = true)
    boolean anyFirmExists();
}
