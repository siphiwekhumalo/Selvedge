package za.selvedge.platform.tenancy;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import za.selvedge.platform.security.CurrentUser;

/**
 * Resolves the firm whose data the current unit of work may touch.
 *
 * <p>Inside an HTTP request the firm comes from the signed access token. Background work and
 * seeding have no token, so they must run inside {@link #runAs(UUID, Supplier)}.
 */
public final class TenantContext {

    private static final ThreadLocal<UUID> OVERRIDE = new ThreadLocal<>();

    private TenantContext() {
    }

    public static Optional<UUID> currentFirmId() {
        UUID override = OVERRIDE.get();
        if (override != null) {
            return Optional.of(override);
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CurrentUser user) {
            return Optional.of(user.firmId());
        }
        return Optional.empty();
    }

    public static UUID requireFirmId() {
        return currentFirmId().orElseThrow(() -> new IllegalStateException("No firm in context"));
    }

    public static <T> T runAs(UUID firmId, Supplier<T> work) {
        UUID previous = OVERRIDE.get();
        OVERRIDE.set(firmId);
        try {
            return work.get();
        } finally {
            if (previous == null) {
                OVERRIDE.remove();
            } else {
                OVERRIDE.set(previous);
            }
        }
    }

    public static void runAs(UUID firmId, Runnable work) {
        runAs(firmId, () -> {
            work.run();
            return null;
        });
    }
}
