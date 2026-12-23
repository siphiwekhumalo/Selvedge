package za.selvedge.identity;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface FirmRepository extends JpaRepository<Firm, UUID> {
}
