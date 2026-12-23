package za.selvedge.clients;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Row-level security limits every query here to the current firm. */
public interface ClientRepository extends JpaRepository<Client, UUID>, JpaSpecificationExecutor<Client> {

    List<Client> findByIdIn(Collection<UUID> ids);

    List<Client> findByIdNumber(String idNumber);

    List<Client> findByRegistrationNumber(String registrationNumber);
}
