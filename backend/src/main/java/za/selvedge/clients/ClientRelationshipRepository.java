package za.selvedge.clients;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** Row-level security limits every query here to the current firm. */
public interface ClientRelationshipRepository extends JpaRepository<ClientRelationship, UUID> {

    List<ClientRelationship> findByEntityClientIdOrderByRoleAscCreatedAtAsc(UUID entityClientId);

    List<ClientRelationship> findByRelatedClientIdOrderByRoleAscCreatedAtAsc(UUID relatedClientId);

    boolean existsByEntityClientIdAndRelatedClientIdAndRole(UUID entityClientId, UUID relatedClientId,
                                                           ClientRelationship.Role role);

    @Modifying
    @Query("delete from ClientRelationship r where r.entityClientId = ?1 or r.relatedClientId = ?1")
    int deleteInvolving(UUID clientId);
}
