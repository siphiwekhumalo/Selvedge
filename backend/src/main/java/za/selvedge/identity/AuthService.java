package za.selvedge.identity;

import java.util.Optional;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import za.selvedge.platform.audit.AuditService;
import za.selvedge.platform.security.CurrentUser;
import za.selvedge.platform.security.TokenService;
import za.selvedge.platform.tenancy.TenantContext;
import za.selvedge.platform.web.ApiExceptions;

@Service
public class AuthService {

    public static final int MIN_PASSWORD_LENGTH = 12;

    private final AppUserRepository users;
    private final PasswordEncoder passwords;
    private final TokenService tokens;
    private final AuditService audit;
    private final TransactionTemplate tx;
    /** Compared against when the email is unknown, so response time does not reveal which emails exist. */
    private final String dummyHash;

    public AuthService(AppUserRepository users, PasswordEncoder passwords, TokenService tokens, AuditService audit,
                       TransactionTemplate tx) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
        this.audit = audit;
        this.tx = tx;
        this.dummyHash = passwords.encode("not-a-real-password-placeholder");
    }

    public LoginResult login(String email, String password) {
        Optional<AppUser> found = users.findByEmail(email.trim());
        if (found.isEmpty()) {
            passwords.matches(password, dummyHash);
            throw new BadCredentialsException("bad credentials");
        }
        AppUser user = found.get();
        if (!passwords.matches(password, user.getPasswordHash()) || !user.isActive()) {
            throw new BadCredentialsException("bad credentials");
        }
        TenantContext.runAs(user.getFirmId(), () -> tx.executeWithoutResult(status -> {
            AppUser managed = users.findById(user.getId()).orElseThrow();
            managed.recordLogin();
            audit.writeAs(managed.toCurrentUser(), "USER_SIGNED_IN", "USER", managed.getId(),
                    managed.getFullName() + " signed in", null);
        }));
        TokenService.IssuedToken token = tokens.issue(user.getId(), user.getFirmId());
        return new LoginResult(token, user.toCurrentUser());
    }

    public void changePassword(CurrentUser current, String currentPassword, String newPassword) {
        validatePassword(newPassword);
        tx.executeWithoutResult(status -> {
            AppUser user = users.findByIdAndFirmId(current.userId(), current.firmId()).orElseThrow();
            if (!passwords.matches(currentPassword, user.getPasswordHash())) {
                throw new ApiExceptions.BadRequest("Your current password is incorrect.");
            }
            user.setPasswordHash(passwords.encode(newPassword));
            audit.write("USER_PASSWORD_CHANGED", "USER", user.getId(), user.getFullName() + " changed their password");
        });
    }

    public static void validatePassword(String password) {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new ApiExceptions.BadRequest("Passwords must be at least " + MIN_PASSWORD_LENGTH + " characters.");
        }
    }

    public record LoginResult(TokenService.IssuedToken token, CurrentUser user) {
    }
}
