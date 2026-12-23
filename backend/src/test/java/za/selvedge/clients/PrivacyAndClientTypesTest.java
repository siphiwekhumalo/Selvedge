package za.selvedge.clients;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import za.selvedge.dev.DemoDataSeeder;
import za.selvedge.platform.security.Role;
import za.selvedge.platform.tenancy.TenantContext;
import za.selvedge.support.Fixtures;
import za.selvedge.support.IntegrationTest;

/** The review fixes: users under row-level security, no leaks of restricted files, erasure, client types. */
class PrivacyAndClientTypesTest extends IntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate tx;

    private <T> T inFirm(UUID firm, String sql, Class<T> type, Object... args) {
        return TenantContext.runAs(firm, () -> tx.execute(s -> jdbc.queryForObject(sql, type, args)));
    }

    private void restrict(Fixtures.Staff owner, String clientId) throws Exception {
        mvc.perform(put("/api/clients/" + clientId + "/access").header("Authorization", owner.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("restricted", true, "userIds", Set.of()))))
                .andExpect(status().isOk());
    }

    // ---- Database rules ---------------------------------------------------------------------

    @Test
    void everyTableWithAFirmHasForcedRowLevelSecurity() {
        List<String> unprotected = jdbc.queryForList("""
                select c.relname from pg_class c join pg_namespace n on n.oid = c.relnamespace
                 where n.nspname = 'public' and c.relkind = 'r'
                   and (c.relname = 'firm' or exists (select 1 from pg_attribute a
                         where a.attrelid = c.oid and a.attname = 'firm_id' and not a.attisdropped))
                   and not (c.relrowsecurity and c.relforcerowsecurity)
                """, String.class);
        assertThat(unprotected).isEmpty();
    }

    @Test
    void usersAndFirmsAreSeparatedByFirm() {
        Fixtures.Staff a = fixtures.firm().staff(Role.PRACTICE_MANAGER);
        Fixtures.Staff b = fixtures.firm().staff(Role.PRACTICE_MANAGER);

        assertThat(inFirm(a.firmId(), "select count(*) from app_user where id = ?", Integer.class, b.id())).isZero();
        assertThat(inFirm(a.firmId(), "select count(*) from firm where id = ?", Integer.class, b.firmId())).isZero();
        assertThat(inFirm(a.firmId(), "select count(*) from app_user where id = ?", Integer.class, a.id())).isOne();
        Integer withoutFirm = tx.execute(s -> jdbc.queryForObject("select count(*) from app_user", Integer.class));
        assertThat(withoutFirm).isZero();
    }

    @Test
    void foreignKeysCannotPointIntoAnotherFirm() {
        Fixtures.Staff a = fixtures.firm().staff(Role.ADVISER);
        Fixtures.Staff b = fixtures.firm().staff(Role.ADVISER);
        assertThatThrownBy(() -> TenantContext.runAs(a.firmId(), () -> tx.executeWithoutResult(s -> jdbc.update(
                "insert into client (id, firm_id, first_name, last_name, adviser_id) values (?, ?, 'X', 'Y', ?)",
                UUID.randomUUID(), a.firmId(), b.id()))))
                .hasMessageContaining("client_adviser_fk");
    }

    // ---- Restricted files do not leak -------------------------------------------------------

    @Test
    void theAuditLogHidesEventsAboutFilesTheViewerCannotOpen() throws Exception {
        var firm = fixtures.firm();
        Fixtures.Staff adviser = firm.staff(Role.ADVISER);
        Fixtures.Staff manager = firm.staff(Role.PRACTICE_MANAGER);
        Fixtures.Staff compliance = firm.staff(Role.COMPLIANCE);
        String id = createClient(adviser, Map.of("firstName", "Quiet", "lastName", "Person")).get("id").asText();
        restrict(adviser, id);

        String managerView = mvc.perform(get("/api/audit?size=200").header("Authorization", manager.bearer()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(managerView).doesNotContain(id).doesNotContain("Quiet");

        String complianceView = mvc.perform(get("/api/audit?size=200").header("Authorization", compliance.bearer()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(complianceView).contains(id);
    }

    @Test
    void aDuplicateIdNumberOnAHiddenFileIsAllowedAndFlaggedNotRevealed() throws Exception {
        var firm = fixtures.firm();
        Fixtures.Staff owner = firm.staff(Role.ADVISER);
        Fixtures.Staff colleague = firm.staff(Role.ADVISER);
        Fixtures.Staff compliance = firm.staff(Role.COMPLIANCE);
        String idNumber = DemoDataSeeder.fakeSaId(LocalDate.of(1980, 3, 14), (int) (Math.random() * 9000));
        String hidden = createClient(owner, Map.of("firstName", "First", "lastName", "Copy", "idNumber", idNumber))
                .get("id").asText();

        // Visible duplicate: refused, with a pointer to the existing client.
        mvc.perform(post("/api/clients").header("Authorization", colleague.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("firstName", "Second", "lastName", "Copy", "idNumber", idNumber))))
                .andExpect(status().isConflict());

        restrict(owner, hidden);
        createClient(colleague, Map.of("firstName", "Second", "lastName", "Copy", "idNumber", idNumber));

        String complianceAudit = mvc.perform(get("/api/audit?size=200").header("Authorization", compliance.bearer()))
                .andReturn().getResponse().getContentAsString();
        assertThat(complianceAudit).contains("POSSIBLE_DUPLICATE");
        String colleagueAudit = mvc.perform(get("/api/clients?q=Copy").header("Authorization", colleague.bearer()))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andReturn().getResponse().getContentAsString();
        assertThat(colleagueAudit).doesNotContain(hidden);
    }

    // ---- Retention and erasure --------------------------------------------------------------

    @Test
    void aFormerClientIsErasedOnlyAfterRetentionAndNotOnLegalHold() throws Exception {
        var firm = fixtures.firm();
        Fixtures.Staff adviser = firm.staff(Role.ADVISER);
        Fixtures.Staff manager = firm.staff(Role.PRACTICE_MANAGER);
        String idNumber = DemoDataSeeder.fakeSaId(LocalDate.of(1950, 7, 1), 4242);
        String id = createClient(adviser, Map.of("firstName", "Gone", "lastName", "Soon", "idNumber", idNumber))
                .get("id").asText();
        mvc.perform(post("/api/clients/" + id + "/fact-find").header("Authorization", adviser.bearer()))
                .andExpect(status().isCreated());

        // Active client: not erasable.
        mvc.perform(post("/api/clients/" + id + "/erase").header("Authorization", manager.bearer()))
                .andExpect(status().isConflict());
        // Advisers may not erase at all.
        mvc.perform(post("/api/clients/" + id + "/erase").header("Authorization", adviser.bearer()))
                .andExpect(status().isForbidden());

        TenantContext.runAs(firm.id, () -> tx.executeWithoutResult(s -> jdbc.update(
                "update client set status = 'INACTIVE', relationship_ended_on = current_date - 2000 where id = ?",
                UUID.fromString(id))));

        mvc.perform(put("/api/clients/" + id + "/legal-hold").header("Authorization", manager.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("hold", true, "reason", "FAIS Ombud complaint"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.retention.erasable").value(false));
        mvc.perform(post("/api/clients/" + id + "/erase").header("Authorization", manager.bearer()))
                .andExpect(status().isConflict());
        mvc.perform(put("/api/clients/" + id + "/legal-hold").header("Authorization", manager.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("hold", false))))
                .andExpect(jsonPath("$.retention.erasable").value(true));

        mvc.perform(get("/api/clients?dueForErasure=true").header("Authorization", manager.bearer()))
                .andExpect(jsonPath("$.items[0].id").value(id));

        mvc.perform(post("/api/clients/" + id + "/erase").header("Authorization", manager.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Erased"))
                .andExpect(jsonPath("$.idNumber").doesNotExist())
                .andExpect(jsonPath("$.retention.erasedAt").exists());

        UUID clientId = UUID.fromString(id);
        assertThat(inFirm(firm.id, "select count(*) from fact_find where client_id = ?", Integer.class, clientId))
                .isZero();
        assertThat(inFirm(firm.id, """
                select count(*) from audit_event where ? = any (client_ids)
                   and action <> 'CLIENT_ERASED' and (summary <> '[erased]' or changes is not null)""",
                Integer.class, clientId)).isZero();
        assertThat(inFirm(firm.id, "select count(*) from audit_event where entity_id = ? and action = 'CLIENT_ERASED'",
                Integer.class, id)).isOne();
        assertThat(inFirm(firm.id, "select count(*) from audit_event where changes::text like ?",
                Integer.class, "%" + idNumber + "%")).isZero();

        // Erased clients drop out of search and cannot be edited.
        mvc.perform(get("/api/clients?q=Gone").header("Authorization", manager.bearer()))
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void theDatabaseRefusesErasureBeforeRetentionEnds() {
        Fixtures.Staff adviser = fixtures.firm().staff(Role.ADVISER);
        UUID id = UUID.randomUUID();
        TenantContext.runAs(adviser.firmId(), () -> tx.executeWithoutResult(s -> jdbc.update("""
                insert into client (id, firm_id, first_name, last_name, status, relationship_ended_on, erased_at)
                values (?, ?, 'Too', 'Early', 'INACTIVE', current_date - 30, now())""", id, adviser.firmId())));
        assertThatThrownBy(() -> inFirm(adviser.firmId(), "select erase_client_records(?)", Integer.class, id))
                .hasMessageContaining("retention");
    }

    // ---- Client types -----------------------------------------------------------------------

    @Test
    void trustsCompaniesAndPassportHoldersAreValidated() throws Exception {
        Fixtures.Staff adviser = fixtures.firm().staff(Role.ADVISER);

        JsonNodeCheck.of(createClient(adviser, Map.of("kind", "TRUST", "legalName", "Dlamini Family Trust",
                "registrationNumber", "IT 1234/2015", "trustType", "INTER_VIVOS")))
                .is("kind", "TRUST").is("displayName", "Dlamini Family Trust").is("registrationCountry", "ZA");
        mvc.perform(post("/api/clients").header("Authorization", adviser.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("kind", "TRUST", "legalName", "Bad Trust", "registrationNumber", "12345"))))
                .andExpect(status().isBadRequest());

        JsonNodeCheck.of(createClient(adviser, Map.of("kind", "COMPANY", "legalName", "Dlamini Holdings (Pty) Ltd",
                "registrationNumber", "2015/123456/07")))
                .is("kind", "COMPANY");
        mvc.perform(post("/api/clients").header("Authorization", adviser.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("kind", "COMPANY", "legalName", "Bad Co", "registrationNumber", "123"))))
                .andExpect(status().isBadRequest());
        // A foreign company's number is not held to the CIPC format.
        createClient(adviser, Map.of("kind", "COMPANY", "legalName", "Overseas GmbH",
                "registrationNumber", "HRB 12345", "registrationCountry", "DE"));

        JsonNodeCheck.of(createClient(adviser, Map.of("firstName", "Amelia", "lastName", "Hart",
                "idType", "PASSPORT", "idNumber", "c1234567", "passportCountry", "gb")))
                .is("idNumber", "C1234567").is("passportCountry", "GB").is("nationality", "GB");
        mvc.perform(post("/api/clients").header("Authorization", adviser.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("firstName", "No", "lastName", "Country",
                                "idType", "PASSPORT", "idNumber", "C1234567"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void relatedPartiesLinkPeopleToTrustsAndHideRestrictedOnes() throws Exception {
        var firm = fixtures.firm();
        Fixtures.Staff adviser = firm.staff(Role.ADVISER);
        Fixtures.Staff colleague = firm.staff(Role.ADVISER);
        String trust = createClient(adviser, Map.of("kind", "TRUST", "legalName", "Naidoo Trust")).get("id").asText();
        String trustee = createClient(adviser, Map.of("firstName", "Ravi", "lastName", "Naidoo")).get("id").asText();
        String beneficiary = createClient(adviser, Map.of("firstName", "Asha", "lastName", "Naidoo")).get("id").asText();

        for (var party : List.of(Map.of("relatedClientId", trustee, "role", "TRUSTEE"),
                Map.of("relatedClientId", beneficiary, "role", "BENEFICIARY"))) {
            mvc.perform(post("/api/clients/" + trust + "/related-parties").header("Authorization", adviser.bearer())
                            .contentType(MediaType.APPLICATION_JSON).content(json(party)))
                    .andExpect(status().isCreated());
        }
        // A director is a company role, not a trust role.
        mvc.perform(post("/api/clients/" + trust + "/related-parties").header("Authorization", adviser.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("relatedClientId", trustee, "role", "DIRECTOR"))))
                .andExpect(status().isBadRequest());

        mvc.perform(get("/api/clients/" + trustee + "/related-parties").header("Authorization", adviser.bearer()))
                .andExpect(jsonPath("$[0].otherClientId").value(trust))
                .andExpect(jsonPath("$[0].role").value("TRUSTEE"));

        restrict(adviser, beneficiary);
        mvc.perform(get("/api/clients/" + trust + "/related-parties").header("Authorization", colleague.bearer()))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].otherClientId").value(trustee));

        // Fact finds are for people.
        mvc.perform(post("/api/clients/" + trust + "/fact-find").header("Authorization", adviser.bearer()))
                .andExpect(status().isBadRequest());
    }

    /** Small helper to keep JSON field checks readable. */
    private record JsonNodeCheck(tools.jackson.databind.JsonNode node) {
        static JsonNodeCheck of(tools.jackson.databind.JsonNode node) {
            return new JsonNodeCheck(node);
        }

        JsonNodeCheck is(String field, String expected) {
            assertThat(node.path(field).asText()).as(field).isEqualTo(expected);
            return this;
        }
    }
}
