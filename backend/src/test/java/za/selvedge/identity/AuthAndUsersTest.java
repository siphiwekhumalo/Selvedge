package za.selvedge.identity;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import za.selvedge.platform.security.Role;
import za.selvedge.support.Fixtures;
import za.selvedge.support.IntegrationTest;

class AuthAndUsersTest extends IntegrationTest {

    @Test
    void wrongPasswordIsRejectedWithoutSayingWhy() throws Exception {
        Fixtures.Staff user = fixtures.firm().staff(Role.ADVISER);
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", user.email(), "password", "wrong-password-here"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Email or password is incorrect."));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", "nobody@nowhere.example", "password", "wrong-password-here"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Email or password is incorrect."));
    }

    @Test
    void apiRequiresAToken() throws Exception {
        mvc.perform(get("/api/clients")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/clients").header("Authorization", "Bearer not-a-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void meDescribesTheUserAndTheirPermissions() throws Exception {
        Fixtures.Staff compliance = fixtures.firm().staff(Role.COMPLIANCE);
        mvc.perform(get("/api/auth/me").header("Authorization", compliance.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("COMPLIANCE"))
                .andExpect(jsonPath("$.roleLabel").value("Compliance officer"))
                .andExpect(jsonPath("$.permissions.length()").value(4));
    }

    @Test
    void deactivatedUsersLoseAccessImmediately() throws Exception {
        var firm = fixtures.firm();
        Fixtures.Staff manager = firm.staff(Role.PRACTICE_MANAGER);
        Fixtures.Staff adviser = firm.staff(Role.ADVISER);
        mvc.perform(get("/api/clients").header("Authorization", adviser.bearer())).andExpect(status().isOk());

        mvc.perform(patch("/api/users/" + adviser.id()).header("Authorization", manager.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("active", false))))
                .andExpect(status().isOk());

        mvc.perform(get("/api/clients").header("Authorization", adviser.bearer())).andExpect(status().isUnauthorized());
    }

    @Test
    void onlyPracticeManagersManageUsers() throws Exception {
        var firm = fixtures.firm();
        Fixtures.Staff manager = firm.staff(Role.PRACTICE_MANAGER);
        Fixtures.Staff adviser = firm.staff(Role.ADVISER);
        Map<String, Object> newUser = Map.of("email", "new.hire@test.example", "fullName", "New Hire",
                "role", "PARAPLANNER", "initialPassword", "a-long-enough-password");

        mvc.perform(post("/api/users").header("Authorization", adviser.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(json(newUser)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/users").header("Authorization", manager.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(json(newUser)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.roleLabel").value("Paraplanner"));
    }

    @Test
    void managersCannotLockThemselvesOut() throws Exception {
        Fixtures.Staff manager = fixtures.firm().staff(Role.PRACTICE_MANAGER);
        mvc.perform(patch("/api/users/" + manager.id()).header("Authorization", manager.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("active", false))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void usersInAnotherFirmCannotBeChanged() throws Exception {
        Fixtures.Staff managerA = fixtures.firm().staff(Role.PRACTICE_MANAGER);
        Fixtures.Staff adviserB = fixtures.firm().staff(Role.ADVISER);
        mvc.perform(patch("/api/users/" + adviserB.id()).header("Authorization", managerA.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("active", false))))
                .andExpect(status().isNotFound());
    }
}
