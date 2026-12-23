package za.selvedge.factfind;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import za.selvedge.platform.security.Role;
import za.selvedge.platform.tenancy.TenantContext;
import za.selvedge.support.Fixtures;
import za.selvedge.support.IntegrationTest;

class FactFindApiTest extends IntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate tx;

    private String path(String clientId) {
        return "/api/clients/" + clientId + "/fact-find";
    }

    private JsonNode start(Fixtures.Staff as, String clientId) throws Exception {
        return read(mvc.perform(post(path(clientId)).header("Authorization", as.bearer()))
                .andExpect(status().isCreated()).andReturn());
    }

    private JsonNode save(Fixtures.Staff as, String clientId, Object data, long lock) throws Exception {
        return read(mvc.perform(put(path(clientId)).header("Authorization", as.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("data", data, "lockVersion", lock))))
                .andExpect(status().isOk()).andReturn());
    }

    private ObjectNode completeData() {
        return objectMapper.valueToTree(FactFindCalculatorTest.complete());
    }

    @Test
    void capturesCompletesAndVersionsAFactFind() throws Exception {
        var firm = fixtures.firm();
        Fixtures.Staff paraplanner = firm.staff(Role.PARAPLANNER);
        Fixtures.Staff adviser = firm.staff(Role.ADVISER);
        String clientId = createClient(adviser, Map.of("firstName", "Fact", "lastName", "Find")).get("id").asText();

        mvc.perform(get(path(clientId)).header("Authorization", adviser.bearer())).andExpect(status().isNoContent());
        JsonNode draft = start(paraplanner, clientId);
        assertThat(draft.get("latestVersionNo").asInt()).isZero();
        assertThat(draft.get("summary").get("missing").size()).isEqualTo(6);

        // Completing an incomplete fact find explains what is missing.
        mvc.perform(post(path(clientId) + "/complete").header("Authorization", adviser.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("lockVersion", draft.get("lockVersion").asLong()))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith("Before completing, capture: Employment status")));

        JsonNode saved = save(paraplanner, clientId, completeData(), draft.get("lockVersion").asLong());
        assertThat(saved.get("summary").get("netWorth").decimalValue()).isEqualByComparingTo("3288000");
        assertThat(saved.get("summary").get("missing").size()).isZero();
        assertThat(saved.get("data").get("dependants").get(0).get("dateOfBirth").asText()).isEqualTo("2015-01-01");

        // Paraplanners prepare; they cannot complete.
        mvc.perform(post(path(clientId) + "/complete").header("Authorization", paraplanner.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("lockVersion", saved.get("lockVersion").asLong()))))
                .andExpect(status().isForbidden());

        JsonNode v1 = read(mvc.perform(post(path(clientId) + "/complete").header("Authorization", adviser.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("lockVersion", saved.get("lockVersion").asLong(), "note", "Initial meeting"))))
                .andExpect(status().isOk()).andReturn());
        assertThat(v1.get("latestVersionNo").asInt()).isEqualTo(1);
        assertThat(v1.get("changedSinceVersion").asBoolean()).isFalse();
        assertThat(v1.get("versions").get(0).get("note").asText()).isEqualTo("Initial meeting");

        // Completing again with no changes is refused.
        mvc.perform(post(path(clientId) + "/complete").header("Authorization", adviser.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("lockVersion", v1.get("lockVersion").asLong()))))
                .andExpect(status().isConflict());

        // Editing the draft afterwards leaves version 1 untouched.
        ObjectNode changed = completeData();
        changed.put("clientNotes", "Now also wants to buy a holiday home.");
        JsonNode edited = save(adviser, clientId, changed, v1.get("lockVersion").asLong());
        assertThat(edited.get("changedSinceVersion").asBoolean()).isTrue();

        mvc.perform(get(path(clientId) + "/versions/1").header("Authorization", adviser.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.clientNotes").value("Wants to retire comfortably."))
                .andExpect(jsonPath("$.summary.monthlySurplus").value(4299.50))
                .andExpect(jsonPath("$.calculatorVersion").value(FactFindCalculator.VERSION));

        // The audit trail names the sections that changed.
        JsonNode history = read(mvc.perform(get("/api/clients/" + clientId + "/history")
                .header("Authorization", adviser.bearer())).andReturn());
        JsonNode latest = history.get("items").get(0);
        assertThat(latest.get("action").asText()).isEqualTo("FACT_FIND_UPDATED");
        assertThat(latest.get("changes").get("sections").get(0).asText()).isEqualTo("Client's own words");
    }

    @Test
    void staleSavesAreRejected() throws Exception {
        Fixtures.Staff adviser = fixtures.firm().staff(Role.ADVISER);
        String clientId = createClient(adviser, Map.of("firstName", "Two", "lastName", "Tabs")).get("id").asText();
        long lock = start(adviser, clientId).get("lockVersion").asLong();
        save(adviser, clientId, completeData(), lock);

        mvc.perform(put(path(clientId)).header("Authorization", adviser.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("data", Map.of("clientNotes", "older tab"), "lockVersion", lock))))
                .andExpect(status().isConflict());
    }

    @Test
    void invalidAmountsAreRejected() throws Exception {
        Fixtures.Staff adviser = fixtures.firm().staff(Role.ADVISER);
        String clientId = createClient(adviser, Map.of("firstName", "Bad", "lastName", "Number")).get("id").asText();
        long lock = start(adviser, clientId).get("lockVersion").asLong();
        Map<String, Object> data = Map.of("income", List.of(Map.of("type", "SALARY", "grossMonthly", -5)));

        mvc.perform(put(path(clientId)).header("Authorization", adviser.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("data", data, "lockVersion", lock))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void dependantsArePrefilledFromTheHousehold() throws Exception {
        Fixtures.Staff adviser = fixtures.firm().staff(Role.ADVISER);
        String parent = createClient(adviser, Map.of("firstName", "Parent", "lastName", "Dube")).get("id").asText();
        String child = createClient(adviser, Map.of("firstName", "Child", "lastName", "Dube",
                "idNumber", "8001015009087")).get("id").asText();
        mvc.perform(post("/api/households").header("Authorization", adviser.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Dube", "members", List.of(
                                Map.of("clientId", parent, "relationship", "PRIMARY"),
                                Map.of("clientId", child, "relationship", "DEPENDANT"))))))
                .andExpect(status().isCreated());

        JsonNode draft = start(adviser, parent);
        JsonNode dependant = draft.get("data").get("dependants").get(0);
        assertThat(dependant.get("name").asText()).isEqualTo("Child Dube");
        assertThat(dependant.get("dateOfBirth").asText()).isEqualTo("1980-01-01");
    }

    @Test
    void restrictedClientsFactFindsAreHiddenToo() throws Exception {
        var firm = fixtures.firm();
        Fixtures.Staff owner = firm.staff(Role.ADVISER);
        Fixtures.Staff colleague = firm.staff(Role.ADVISER);
        String clientId = createClient(owner, Map.of("firstName", "Quiet", "lastName", "One")).get("id").asText();
        start(owner, clientId);
        mvc.perform(put("/api/clients/" + clientId + "/access").header("Authorization", owner.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("restricted", true))))
                .andExpect(status().isOk());

        mvc.perform(get(path(clientId)).header("Authorization", colleague.bearer())).andExpect(status().isNotFound());
    }

    @Test
    void completedVersionsCannotBeAlteredInTheDatabase() throws Exception {
        var firm = fixtures.firm();
        Fixtures.Staff adviser = firm.staff(Role.ADVISER);
        String clientId = createClient(adviser, Map.of("firstName", "Frozen", "lastName", "Version")).get("id").asText();
        long lock = start(adviser, clientId).get("lockVersion").asLong();
        long saved = save(adviser, clientId, completeData(), lock).get("lockVersion").asLong();
        mvc.perform(post(path(clientId) + "/complete").header("Authorization", adviser.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("lockVersion", saved))))
                .andExpect(status().isOk());

        Throwable error = null;
        try {
            TenantContext.runAs(firm.id, () -> tx.executeWithoutResult(s ->
                    jdbc.update("update fact_find_version set note = 'changed' where version_no = 1")));
        } catch (Exception e) {
            error = e;
        }
        assertThat(error).isNotNull();
        assertThat(NestedExceptionUtils.getMostSpecificCause(error).getMessage()).contains("permission denied");
    }
}
