package za.selvedge.identity;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import za.selvedge.platform.audit.AuditService;
import za.selvedge.platform.security.CurrentUser;
import za.selvedge.platform.security.Role;
import za.selvedge.platform.web.ApiExceptions;

/** The firm's staff list. Everyone may read it (to pick an adviser); only practice managers change it. */
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final AppUserRepository users;
    private final PasswordEncoder passwords;
    private final AuditService audit;

    public UserController(AppUserRepository users, PasswordEncoder passwords, AuditService audit) {
        this.users = users;
        this.passwords = passwords;
        this.audit = audit;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<UserView> list() {
        return users.findByFirmIdOrderByFullName(CurrentUser.get().firmId()).stream().map(UserView::of).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    @Transactional
    public UserView create(@Valid @RequestBody CreateUser request) {
        AuthService.validatePassword(request.initialPassword());
        if (users.findByEmail(request.email()).isPresent()) {
            throw new ApiExceptions.Conflict("A user with this email already exists.");
        }
        AppUser user = users.save(new AppUser(CurrentUser.get().firmId(), request.email(), request.fullName(),
                request.role(), passwords.encode(request.initialPassword())));
        audit.write("USER_CREATED", "USER", user.getId(),
                "Added " + user.getFullName() + " as " + user.getRole().label(),
                Map.of("email", user.getEmail(), "role", user.getRole().name()));
        return UserView.of(user);
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    @Transactional
    public UserView update(@PathVariable UUID id, @Valid @RequestBody UpdateUser request) {
        CurrentUser me = CurrentUser.get();
        AppUser user = users.findByIdAndFirmId(id, me.firmId())
                .orElseThrow(() -> new ApiExceptions.NotFound("User not found."));
        if (user.getId().equals(me.userId()) && (Boolean.FALSE.equals(request.active())
                || (request.role() != null && request.role() != user.getRole()))) {
            throw new ApiExceptions.BadRequest("You cannot deactivate yourself or change your own role.");
        }
        Map<String, Object> before = snapshot(user);
        if (request.fullName() != null && !request.fullName().isBlank()) {
            user.setFullName(request.fullName());
        }
        if (request.role() != null) {
            user.setRole(request.role());
        }
        if (request.active() != null) {
            user.setActive(request.active());
        }
        Map<String, Object> changes = AuditService.diff(before, snapshot(user));
        if (!changes.isEmpty()) {
            audit.write("USER_UPDATED", "USER", user.getId(), "Updated " + user.getFullName(), changes);
        }
        return UserView.of(user);
    }

    private static Map<String, Object> snapshot(AppUser u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("fullName", u.getFullName());
        m.put("role", u.getRole().name());
        m.put("active", u.isActive());
        return m;
    }

    public record CreateUser(@NotBlank @Email String email, @NotBlank String fullName, @NotNull Role role,
                             @NotBlank String initialPassword) {
    }

    public record UpdateUser(String fullName, Role role, Boolean active) {
    }

    public record UserView(UUID id, String email, String fullName, Role role, String roleLabel, boolean active,
                           Instant lastLoginAt) {
        static UserView of(AppUser u) {
            return new UserView(u.getId(), u.getEmail(), u.getFullName(), u.getRole(), u.getRole().label(),
                    u.isActive(), u.getLastLoginAt());
        }
    }
}
