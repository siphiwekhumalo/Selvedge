package za.selvedge.identity;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import za.selvedge.platform.security.CurrentUser;
import za.selvedge.platform.security.Permission;
import za.selvedge.platform.security.Role;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;
    private final FirmRepository firms;

    public AuthController(AuthService auth, FirmRepository firms) {
        this.auth = auth;
        this.firms = firms;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        AuthService.LoginResult result = auth.login(request.email(), request.password());
        return new LoginResponse(result.token().value(), result.token().expiresAt(), me(result.user()));
    }

    @GetMapping("/me")
    public Me me() {
        return me(CurrentUser.get());
    }

    @PostMapping("/password")
    public void changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        auth.changePassword(CurrentUser.get(), request.currentPassword(), request.newPassword());
    }

    private Me me(CurrentUser user) {
        String firmName = firms.findById(user.firmId()).map(Firm::getName).orElse("");
        return new Me(user.userId(), user.email(), user.fullName(), user.role(), user.role().label(),
                user.firmId(), firmName, user.role().permissions());
    }

    public record LoginRequest(@NotBlank String email, @NotBlank String password) {
    }

    public record ChangePasswordRequest(@NotBlank String currentPassword, @NotBlank String newPassword) {
    }

    public record LoginResponse(String accessToken, Instant expiresAt, Me user) {
    }

    public record Me(UUID id, String email, String fullName, Role role, String roleLabel, UUID firmId,
                     String firmName, Set<Permission> permissions) {
    }
}
