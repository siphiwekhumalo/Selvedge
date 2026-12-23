package za.selvedge.platform.audit;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import za.selvedge.platform.web.PageResponse;

@RestController
@RequestMapping("/api/audit")
public class AuditController {

    private final AuditService audit;

    public AuditController(AuditService audit) {
        this.audit = audit;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('AUDIT_READ')")
    public PageResponse<AuditEventView> search(
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) String entityId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return PageResponse.of(
                audit.search(entityType, entityId, PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 200)))
                        .map(AuditEventView::of));
    }

    public record AuditEventView(long id, Instant occurredAt, UUID actorUserId, String actorName, String action,
                                 String entityType, String entityId, String summary, Map<String, Object> changes) {
        public static AuditEventView of(AuditEvent e) {
            return new AuditEventView(e.getId(), e.getOccurredAt(), e.getActorUserId(), e.getActorName(),
                    e.getAction(), e.getEntityType(), e.getEntityId(), e.getSummary(), e.getChanges());
        }
    }
}
