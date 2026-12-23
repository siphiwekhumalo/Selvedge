package za.selvedge.platform.audit;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import za.selvedge.platform.security.CurrentUser;
import za.selvedge.platform.security.Permission;
import za.selvedge.platform.tenancy.TenantContext;

/**
 * Writes the firm's audit trail. Events are written in the caller's transaction, so a change and
 * its audit record are committed together or not at all.
 */
@Service
public class AuditService {

    private final AuditRepository repository;

    public AuditService(AuditRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void write(String action, String entityType, Object entityId, String summary) {
        write(action, entityType, entityId, summary, null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void write(String action, String entityType, Object entityId, String summary, Map<String, Object> changes) {
        writeAs(currentUserOrNull(), action, entityType, entityId, summary, changes, List.of());
    }

    /**
     * @param relatedClients clients the event concerns besides a CLIENT entity itself, such as the
     *                       members of a household. The event is hidden from anyone who cannot open
     *                       one of them, and redacted if one of them is erased.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void write(String action, String entityType, Object entityId, String summary, Map<String, Object> changes,
                      Collection<UUID> relatedClients) {
        writeAs(currentUserOrNull(), action, entityType, entityId, summary, changes, relatedClients);
    }

    /** For events with no signed-in user yet, such as a sign-in itself. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void writeAs(CurrentUser actor, String action, String entityType, Object entityId, String summary,
                        Map<String, Object> changes) {
        writeAs(actor, action, entityType, entityId, summary, changes, List.of());
    }

    private void writeAs(CurrentUser actor, String action, String entityType, Object entityId, String summary,
                         Map<String, Object> changes, Collection<UUID> relatedClients) {
        UUID firmId = TenantContext.requireFirmId();
        Set<UUID> clientIds = new LinkedHashSet<>(relatedClients);
        if ("CLIENT".equals(entityType) && entityId instanceof UUID id) {
            clientIds.add(id);
        }
        repository.save(new AuditEvent(
                firmId,
                actor == null ? null : actor.userId(),
                actor == null ? "System" : actor.fullName(),
                action,
                entityType,
                entityId == null ? null : entityId.toString(),
                summary,
                changes == null || changes.isEmpty() ? null : changes,
                clientIds.toArray(UUID[]::new)));
    }

    @Transactional(readOnly = true)
    public Page<AuditEvent> search(String entityType, String entityId, Pageable pageable) {
        CurrentUser viewer = CurrentUser.get();
        return repository.search(entityType, entityId, viewer.can(Permission.CLIENT_READ_ALL_RESTRICTED),
                viewer.userId(), pageable);
    }

    /** Field-by-field difference between two snapshots, as {field: {from, to}}. */
    public static Map<String, Object> diff(Map<String, ?> before, Map<String, ?> after) {
        Map<String, Object> changes = new LinkedHashMap<>();
        for (Map.Entry<String, ?> entry : after.entrySet()) {
            String key = entry.getKey();
            Object from = before == null ? null : before.get(key);
            Object to = entry.getValue();
            if (!Objects.equals(from, to)) {
                Map<String, Object> change = new LinkedHashMap<>();
                change.put("from", from);
                change.put("to", to);
                changes.put(key, change);
            }
        }
        return changes;
    }

    private static CurrentUser currentUserOrNull() {
        try {
            return CurrentUser.get();
        } catch (IllegalStateException e) {
            return null;
        }
    }
}
