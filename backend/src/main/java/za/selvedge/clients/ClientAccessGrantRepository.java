package za.selvedge.clients;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ClientAccessGrantRepository extends JpaRepository<ClientAccessGrant, ClientAccessGrant.Key> {

    boolean existsByClientIdAndUserId(UUID clientId, UUID userId);

    List<ClientAccessGrant> findByClientId(UUID clientId);

    void deleteByClientId(UUID clientId);
}
