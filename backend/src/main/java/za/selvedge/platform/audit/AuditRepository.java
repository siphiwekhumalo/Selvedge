package za.selvedge.platform.audit;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/**
 * Row-level security limits every query here to the current firm. Search also hides events about
 * restricted clients the reader may not open, unless they supervise all files.
 */
public interface AuditRepository extends JpaRepository<AuditEvent, Long> {

    String VISIBLE = """
            from audit_event e
            where (cast(:entityType as text) is null or e.entity_type = cast(:entityType as text))
              and (cast(:entityId as text) is null or e.entity_id = cast(:entityId as text))
              and (:seeAll or not exists (
                    select 1 from client c
                    where c.id = any (e.client_ids)
                      and c.restricted
                      and c.adviser_id is distinct from :viewer
                      and not exists (select 1 from client_access_grant g
                                      where g.client_id = c.id and g.user_id = :viewer)))
            """;

    @Query(value = "select e.* " + VISIBLE + " order by e.occurred_at desc, e.id desc",
            countQuery = "select count(*) " + VISIBLE,
            nativeQuery = true)
    Page<AuditEvent> search(String entityType, String entityId, boolean seeAll, UUID viewer, Pageable pageable);
}
