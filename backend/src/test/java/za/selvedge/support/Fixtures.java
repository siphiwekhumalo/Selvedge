package za.selvedge.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.springframework.boot.test.context.TestComponent;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import za.selvedge.identity.AppUser;
import za.selvedge.identity.AppUserRepository;
import za.selvedge.identity.Firm;
import za.selvedge.identity.FirmRepository;
import za.selvedge.platform.security.Role;
import za.selvedge.platform.tenancy.TenantContext;

/** Builds isolated firms and staff for each test, and signs them in through the real endpoint. */
@TestComponent
public class Fixtures {

    public static final String PASSWORD = "correct-horse-battery";

    private final FirmRepository firms;
    private final AppUserRepository users;
    private final PasswordEncoder passwords;
    private final ObjectProvider<MockMvc> mvc;
    private final JsonMapper json;

    public Fixtures(FirmRepository firms, AppUserRepository users, PasswordEncoder passwords, ObjectProvider<MockMvc> mvc,
                    JsonMapper json) {
        this.firms = firms;
        this.users = users;
        this.passwords = passwords;
        this.mvc = mvc;
        this.json = json;
    }

    public TestFirm firm() {
        Firm firm = new Firm("Test Firm " + UUID.randomUUID().toString().substring(0, 8), null);
        TenantContext.runAs(firm.getId(), () -> firms.save(firm));
        return new TestFirm(firm.getId());
    }

    public class TestFirm {
        public final UUID id;

        TestFirm(UUID id) {
            this.id = id;
        }

        public Staff staff(Role role) {
            String email = role.name().toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 8) + "@test.example";
            AppUser user = new AppUser(id, email, role.label() + " " + email.substring(0, 6), role,
                    passwords.encode(PASSWORD));
            TenantContext.runAs(id, () -> users.save(user));
            return new Staff(user.getId(), id, email, login(email));
        }
    }

    public record Staff(UUID id, UUID firmId, String email, String token) {
        public String bearer() {
            return "Bearer " + token;
        }
    }

    public String login(String email) {
        try {
            String body = mvc.getObject().perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(java.util.Map.of("email", email, "password", PASSWORD))))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            JsonNode node = json.readTree(body);
            return node.get("accessToken").asText();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
