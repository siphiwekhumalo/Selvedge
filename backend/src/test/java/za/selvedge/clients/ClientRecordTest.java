package za.selvedge.clients;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import tools.jackson.databind.JsonNode;

import za.selvedge.platform.security.Role;
import za.selvedge.support.Fixtures;
import za.selvedge.support.IntegrationTest;

class ClientRecordTest extends IntegrationTest {

    @Test
    void createsAClientAndDerivesDateOfBirthFromTheIdNumber() throws Exception {
        Fixtures.Staff adviser = fixtures.firm().staff(Role.ADVISER);
        JsonNode client = createClient(adviser, Map.of(
                "firstName", "Naledi", "lastName", "Sithole", "idNumber", "800101 5009 087",
                "email", "Naledi@Example.com"));

        assertThat(client.get("idNumber").asText()).isEqualTo("8001015009087");
        assertThat(client.get("idType").asText()).isEqualTo("SA_ID");
        assertThat(client.get("dateOfBirth").asText()).isEqualTo("1980-01-01");
        assertThat(client.get("email").asText()).isEqualTo("naledi@example.com");
        assertThat(client.get("adviserId").asText()).isEqualTo(adviser.id().toString());
        assertThat(client.get("status").asText()).isEqualTo("PROSPECT");
    }

    @Test
    void rejectsAnInvalidIdNumberWithAPlainReason() throws Exception {
        Fixtures.Staff adviser = fixtures.firm().staff(Role.ADVISER);
        mvc.perform(post("/api/clients").header("Authorization", adviser.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("firstName", "A", "lastName", "B", "idNumber", "8001015009088"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The ID number's check digit is wrong. Check for a typing error."));
    }

    @Test
    void rejectsADuplicateIdNumberInTheSameFirm() throws Exception {
        Fixtures.Staff adviser = fixtures.firm().staff(Role.ADVISER);
        createClient(adviser, Map.of("firstName", "One", "lastName", "Person", "idNumber", "8001015009087"));
        mvc.perform(post("/api/clients").header("Authorization", adviser.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("firstName", "Two", "lastName", "Person", "idNumber", "8001015009087"))))
                .andExpect(status().isConflict());
    }

    @Test
    void searchMatchesEveryWordAcrossNameEmailAndIdNumber() throws Exception {
        Fixtures.Staff adviser = fixtures.firm().staff(Role.ADVISER);
        createClient(adviser, Map.of("firstName", "Johannes", "preferredName", "Johan", "lastName", "Botha"));
        createClient(adviser, Map.of("firstName", "Johanna", "lastName", "Smit"));

        mvc.perform(get("/api/clients?q=johan bot").header("Authorization", adviser.bearer()))
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].displayName").value("Johan Botha"));
        mvc.perform(get("/api/clients?q=johan").header("Authorization", adviser.bearer()))
                .andExpect(jsonPath("$.totalItems").value(2));
    }

    @Test
    void staleUpdatesAreRejected() throws Exception {
        Fixtures.Staff adviser = fixtures.firm().staff(Role.ADVISER);
        JsonNode client = createClient(adviser, Map.of("firstName", "Stale", "lastName", "Edit"));
        String id = client.get("id").asText();

        Map<String, Object> first = new HashMap<>(Map.of("firstName", "Fresh", "lastName", "Edit", "version", 0));
        mvc.perform(put("/api/clients/" + id).header("Authorization", adviser.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(json(first)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1));

        Map<String, Object> second = new HashMap<>(Map.of("firstName", "Older", "lastName", "Edit", "version", 0));
        mvc.perform(put("/api/clients/" + id).header("Authorization", adviser.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(json(second)))
                .andExpect(status().isConflict());
    }

    @Test
    void updatesAreAuditedFieldByField() throws Exception {
        var firm = fixtures.firm();
        Fixtures.Staff adviser = firm.staff(Role.ADVISER);
        Fixtures.Staff manager = firm.staff(Role.PRACTICE_MANAGER);
        JsonNode client = createClient(adviser, Map.of("firstName", "Audit", "lastName", "Me", "mobile", "082 555 0000"));
        String id = client.get("id").asText();

        mvc.perform(put("/api/clients/" + id).header("Authorization", adviser.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("firstName", "Audit", "lastName", "Me", "mobile", "0825551111",
                                "adviserId", adviser.id(), "version", 0))))
                .andExpect(status().isOk());

        JsonNode events = read(mvc.perform(get("/api/audit?entityType=CLIENT&entityId=" + id)
                .header("Authorization", manager.bearer())).andReturn());
        JsonNode latest = events.get("items").get(0);
        assertThat(latest.get("action").asText()).isEqualTo("CLIENT_UPDATED");
        assertThat(latest.get("changes").get("mobile").get("from").asText()).isEqualTo("0825550000");
        assertThat(latest.get("changes").get("mobile").get("to").asText()).isEqualTo("0825551111");
        assertThat(latest.get("changes").has("firstName")).isFalse();
    }

    @Test
    void restrictedFilesAreHiddenFromColleaguesButNotFromCompliance() throws Exception {
        var firm = fixtures.firm();
        Fixtures.Staff owner = firm.staff(Role.ADVISER);
        Fixtures.Staff colleague = firm.staff(Role.ADVISER);
        Fixtures.Staff paraplanner = firm.staff(Role.PARAPLANNER);
        Fixtures.Staff compliance = firm.staff(Role.COMPLIANCE);
        JsonNode client = createClient(owner, Map.of("firstName", "Private", "lastName", "Person"));
        String id = client.get("id").asText();

        mvc.perform(put("/api/clients/" + id + "/access").header("Authorization", owner.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("restricted", true, "userIds", Set.of(paraplanner.id())))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.restricted").value(true))
                .andExpect(jsonPath("$.access.length()").value(1));

        mvc.perform(get("/api/clients/" + id).header("Authorization", colleague.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/clients?q=Private").header("Authorization", colleague.bearer()))
                .andExpect(jsonPath("$.totalItems").value(0));
        mvc.perform(get("/api/clients/" + id).header("Authorization", paraplanner.bearer()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/clients/" + id).header("Authorization", compliance.bearer()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/clients?q=Private").header("Authorization", owner.bearer()))
                .andExpect(jsonPath("$.totalItems").value(1));
    }

    @Test
    void onlyTheClientsAdviserCanRestrictIt() throws Exception {
        var firm = fixtures.firm();
        Fixtures.Staff owner = firm.staff(Role.ADVISER);
        Fixtures.Staff colleague = firm.staff(Role.ADVISER);
        Fixtures.Staff paraplanner = firm.staff(Role.PARAPLANNER);
        String id = createClient(owner, Map.of("firstName", "Guarded", "lastName", "File")).get("id").asText();
        String body = json(Map.of("restricted", true, "userIds", List.of()));

        mvc.perform(put("/api/clients/" + id + "/access").header("Authorization", colleague.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mvc.perform(put("/api/clients/" + id + "/access").header("Authorization", paraplanner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
    }

    @Test
    void openingAFileIsRecordedInItsHistory() throws Exception {
        var firm = fixtures.firm();
        Fixtures.Staff adviser = firm.staff(Role.ADVISER);
        Fixtures.Staff compliance = firm.staff(Role.COMPLIANCE);
        String id = createClient(adviser, Map.of("firstName", "Viewed", "lastName", "File")).get("id").asText();

        mvc.perform(get("/api/clients/" + id).header("Authorization", compliance.bearer())).andExpect(status().isOk());

        JsonNode history = read(mvc.perform(get("/api/clients/" + id + "/history")
                .header("Authorization", adviser.bearer())).andReturn());
        JsonNode latest = history.get("items").get(0);
        assertThat(latest.get("action").asText()).isEqualTo("CLIENT_VIEWED");
        assertThat(latest.get("actorUserId").asText()).isEqualTo(compliance.id().toString());
    }

    @Test
    void complianceCannotEditClients() throws Exception {
        Fixtures.Staff compliance = fixtures.firm().staff(Role.COMPLIANCE);
        mvc.perform(post("/api/clients").header("Authorization", compliance.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("firstName", "No", "lastName", "Access"))))
                .andExpect(status().isForbidden());
    }
}
