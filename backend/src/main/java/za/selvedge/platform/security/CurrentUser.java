package za.selvedge.platform.security;

import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** The signed-in person, resolved from the access token and the user table on every request. */
public record CurrentUser(UUID userId, UUID firmId, String email, String fullName, Role role) {

    public boolean can(Permission permission) {
        return role.can(permission);
    }

    public static CurrentUser get() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CurrentUser user) {
            return user;
        }
        throw new IllegalStateException("No signed-in user");
    }
}
