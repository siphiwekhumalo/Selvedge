package za.selvedge.households;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import tools.jackson.databind.JsonNode;

import za.selvedge.platform.security.Role;
import za.selvedge.support.Fixtures;
import za.selvedge.support.IntegrationTest;

class HouseholdTest extends IntegrationTest {

    private static Map<String, Object> member(String clientId, String relationship) {
        return Map.of("clientId", clientId, "relationship", relationship);
    }

    private JsonNode createHousehold(Fixtures.Staff as, String name, List<Map<String, Object>> members) throws Exception {
        return read(mvc.perform(post("/api/households").header("Authorization", as.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", name, "members", members))))
                .andExpect(status().isCreated())
                .andReturn());
    }

    @Test
    void groupsClientsAndFindsTheHouseholdFromAMember() throws Exception {
        Fixtures.Staff adviser = fixtures.firm().staff(Role.ADVISER);
        String a = createClient(adviser, Map.of("firstName", "Mpho", "lastName", "Mokoena")).get("id").asText();
        String b = createClient(adviser, Map.of("firstName", "Kagiso", "lastName", "Mokoena")).get("id").asText();

        createHousehold(adviser, "Mokoena", List.of(member(a, "PRIMARY"), member(b, "SPOUSE")));

        mvc.perform(get("/api/households/by-client/" + b).header("Authorization", adviser.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Mokoena"))
                .andExpect(jsonPath("$.members[0].relationship").value("PRIMARY"))
                .andExpect(jsonPath("$.members[1].displayName").value("Kagiso Mokoena"));
    }

    @Test
    void needsExactlyOnePrimaryMember() throws Exception {
        Fixtures.Staff adviser = fixtures.firm().staff(Role.ADVISER);
        String a = createClient(adviser, Map.of("firstName", "A", "lastName", "One")).get("id").asText();
        String b = createClient(adviser, Map.of("firstName", "B", "lastName", "Two")).get("id").asText();

        mvc.perform(post("/api/households").header("Authorization", adviser.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Two heads",
                                "members", List.of(member(a, "PRIMARY"), member(b, "PRIMARY"))))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aClientBelongsToOneHouseholdAtATime() throws Exception {
        Fixtures.Staff adviser = fixtures.firm().staff(Role.ADVISER);
        String a = createClient(adviser, Map.of("firstName", "Only", "lastName", "Once")).get("id").asText();
        createHousehold(adviser, "First", List.of(member(a, "PRIMARY")));

        mvc.perform(post("/api/households").header("Authorization", adviser.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Second", "members", List.of(member(a, "PRIMARY"))))))
                .andExpect(status().isConflict());
    }

    @Test
    void membershipChangesBumpTheVersionAndStaleEditsFail() throws Exception {
        Fixtures.Staff adviser = fixtures.firm().staff(Role.ADVISER);
        String a = createClient(adviser, Map.of("firstName", "Ver", "lastName", "Sion")).get("id").asText();
        String b = createClient(adviser, Map.of("firstName", "Kid", "lastName", "Sion")).get("id").asText();
        JsonNode h = createHousehold(adviser, "Sion", List.of(member(a, "PRIMARY")));
        String id = h.get("id").asText();

        mvc.perform(put("/api/households/" + id).header("Authorization", adviser.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Sion", "version", 0,
                                "members", List.of(member(a, "PRIMARY"), member(b, "DEPENDANT"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.members.length()").value(2));

        mvc.perform(put("/api/households/" + id).header("Authorization", adviser.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Sion", "version", 0, "members", List.of(member(a, "PRIMARY"))))))
                .andExpect(status().isConflict());
    }

    @Test
    void restrictedMembersAreLeftOutAndKeptForColleagues() throws Exception {
        var firm = fixtures.firm();
        Fixtures.Staff owner = firm.staff(Role.ADVISER);
        Fixtures.Staff colleague = firm.staff(Role.ADVISER);
        String a = createClient(owner, Map.of("firstName", "Open", "lastName", "Member")).get("id").asText();
        String b = createClient(owner, Map.of("firstName", "Secret", "lastName", "Member")).get("id").asText();
        String c = createClient(colleague, Map.of("firstName", "New", "lastName", "Child")).get("id").asText();
        String id = createHousehold(owner, "Mixed", List.of(member(a, "PRIMARY"), member(b, "SPOUSE")))
                .get("id").asText();
        mvc.perform(put("/api/clients/" + b + "/access").header("Authorization", owner.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("restricted", true, "userIds", Set.of()))))
                .andExpect(status().isOk());

        // Nothing in the response shows that a second member exists.
        String body = mvc.perform(get("/api/households/" + id).header("Authorization", colleague.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members.length()").value(1))
                .andExpect(jsonPath("$.members[0].clientId").value(a))
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(body).doesNotContain(b).doesNotContain("Secret");

        // The colleague edits the part they can see; the hidden member stays.
        long version = read(mvc.perform(get("/api/households/" + id).header("Authorization", colleague.bearer()))
                .andReturn()).get("version").asLong();
        mvc.perform(put("/api/households/" + id).header("Authorization", colleague.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Mixed", "version", version,
                                "members", List.of(member(a, "PRIMARY"), member(c, "DEPENDANT"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members.length()").value(2));
        mvc.perform(get("/api/households/" + id).header("Authorization", owner.bearer()))
                .andExpect(jsonPath("$.members.length()").value(3));

        // Dissolving removes only what the colleague can see; the owner still has the household.
        mvc.perform(delete("/api/households/" + id).header("Authorization", colleague.bearer()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/households/" + id).header("Authorization", colleague.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/households/" + id).header("Authorization", owner.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members.length()").value(1))
                .andExpect(jsonPath("$.members[0].clientId").value(b))
                .andExpect(jsonPath("$.members[0].relationship").value("PRIMARY"));
    }

    @Test
    void aHouseholdWithOnlyHiddenMembersDoesNotExistForColleagues() throws Exception {
        var firm = fixtures.firm();
        Fixtures.Staff owner = firm.staff(Role.ADVISER);
        Fixtures.Staff colleague = firm.staff(Role.ADVISER);
        String a = createClient(owner, Map.of("firstName", "Only", "lastName", "Hidden")).get("id").asText();
        String id = createHousehold(owner, "Hidden", List.of(member(a, "PRIMARY"))).get("id").asText();
        mvc.perform(put("/api/clients/" + a + "/access").header("Authorization", owner.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("restricted", true, "userIds", Set.of()))))
                .andExpect(status().isOk());

        mvc.perform(get("/api/households/" + id).header("Authorization", colleague.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/households").header("Authorization", colleague.bearer()))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void trustsAndCompaniesCannotJoinAHousehold() throws Exception {
        Fixtures.Staff adviser = fixtures.firm().staff(Role.ADVISER);
        String trust = createClient(adviser, Map.of("kind", "TRUST", "legalName", "Mokoena Family Trust"))
                .get("id").asText();
        mvc.perform(post("/api/households").header("Authorization", adviser.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Trust", "members", List.of(member(trust, "PRIMARY"))))))
                .andExpect(status().isBadRequest());
    }
}
