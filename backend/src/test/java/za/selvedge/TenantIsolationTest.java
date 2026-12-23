package za.selvedge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.JsonNode;

import za.selvedge.platform.security.Role;
import za.selvedge.platform.tenancy.TenantContext;
import za.selvedge.support.Fixtures;
import za.selvedge.support.IntegrationTest;

/** One firm must never see or change another firm's data, through the API or the database. */
class TenantIsolationTest extends IntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate tx;

    @Test
    void anotherFirmsClientIsInvisibleThroughTheApi() throws Exception {
        Fixtures.Staff alice = fixtures.firm().staff(Role.ADVISER);
        Fixtures.Staff bob = fixtures.firm().staff(Role.COMPLIANCE);
        JsonNode client = createClient(alice, Map.of("firstName", "Zanele", "lastName", "Isolation"));
        String id = client.get("id").asText();

        mvc.perform(get("/api/clients/" + id).header("Authorization", bob.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/clients?q=Isolation").header("Authorization", bob.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(0));
        mvc.perform(get("/api/clients?q=Isolation").header("Authorization", alice.bearer()))
                .andExpect(jsonPath("$.totalItems").value(1));
    }

    @Test
    void theDatabaseHidesEveryClientWhenNoFirmIsSet() throws Exception {
        Fixtures.Staff alice = fixtures.firm().staff(Role.ADVISER);
        createClient(alice, Map.of("firstName", "Hidden", "lastName", "Row"));

        Integer withoutFirm = tx.execute(s -> jdbc.queryForObject("select count(*) from client", Integer.class));
        assertThat(withoutFirm).isZero();
    }

    @Test
    void theDatabaseRejectsWritesIntoAnotherFirm() {
        UUID firmA = fixtures.firm().id;
        UUID firmB = fixtures.firm().id;
        Throwable error = null;
        try {
            TenantContext.runAs(firmA, () -> tx.executeWithoutResult(s -> jdbc.update(
                    "insert into client (id, firm_id, first_name, last_name) values (?, ?, 'Cross', 'Firm')",
                    UUID.randomUUID(), firmB)));
        } catch (Exception e) {
            error = e;
        }
        assertThat(error).isNotNull();
        assertThat(rootMessage(error)).contains("row-level security");
    }

    @Test
    void theApplicationCannotAlterOrDeleteAuditEvents() throws Exception {
        Fixtures.Staff alice = fixtures.firm().staff(Role.ADVISER);
        createClient(alice, Map.of("firstName", "Tamper", "lastName", "Proof"));
        UUID firm = jdbc.queryForObject("select firm_id from app_user where id = ?", UUID.class, alice.id());

        for (String sql : new String[] {"update audit_event set summary = 'edited'", "delete from audit_event"}) {
            Throwable error = null;
            try {
                TenantContext.runAs(firm, () -> tx.executeWithoutResult(s -> jdbc.update(sql)));
            } catch (Exception e) {
                error = e;
            }
            assertThat(error).as(sql).isNotNull();
            assertThat(rootMessage(error)).as(sql).contains("permission denied");
        }
    }

    @Test
    void auditTrailIsSeparatedByFirm() throws Exception {
        Fixtures.Staff managerA = fixtures.firm().staff(Role.PRACTICE_MANAGER);
        Fixtures.Staff managerB = fixtures.firm().staff(Role.PRACTICE_MANAGER);
        JsonNode client = createClient(managerA, Map.of("firstName", "Audit", "lastName", "Separate"));
        String id = client.get("id").asText();

        mvc.perform(get("/api/audit?entityType=CLIENT&entityId=" + id).header("Authorization", managerA.bearer()))
                .andExpect(jsonPath("$.totalItems").value(1));
        mvc.perform(get("/api/audit?entityType=CLIENT&entityId=" + id).header("Authorization", managerB.bearer()))
                .andExpect(jsonPath("$.totalItems").value(0));
    }

    private static String rootMessage(Throwable error) {
        return NestedExceptionUtils.getMostSpecificCause(error).getMessage();
    }
}
