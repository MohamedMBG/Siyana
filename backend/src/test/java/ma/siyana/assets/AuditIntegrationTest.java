package ma.siyana.assets;

import static ma.siyana.assets.SiteIntegrationTest.account;
import static ma.siyana.assets.SiteIntegrationTest.assertProblem;
import static ma.siyana.assets.SiteIntegrationTest.login;
import static ma.siyana.assets.SiteIntegrationTest.run;
import static ma.siyana.assets.SiteIntegrationTest.send;
import static ma.siyana.assets.SiteIntegrationTest.site;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jayway.jsonpath.JsonPath;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

class AuditIntegrationTest {
    private static final String EVENTS =
            """
            SELECT actor_id, action, resource_type, resource_id, CAST(details AS text) AS details,
                   occurred_at
            FROM siyana.audit_events ORDER BY id
            """;

    @Test
    void SOC05_administrationChangesKeepTheirAuthorAndServerDate() throws Exception {
        run((jdbc, http, api) -> {
            UUID admin = account(jdbc, "admin@example.invalid", "ADMIN");
            UUID technician = account(jdbc, "technician@example.invalid");
            String token = login(http, api, "admin@example.invalid");
            Instant before = Instant.now().truncatedTo(ChronoUnit.MICROS);

            var site =
                    send(
                            http,
                            "POST",
                            api + "admin/sites",
                            token,
                            "{\"code\":\" RAB \",\"name\":\"Usine de Rabat\"}");
            assertThat(site.statusCode()).isEqualTo(201);
            String siteId = JsonPath.read(site.body(), "$.id");
            var line =
                    send(
                            http,
                            "POST",
                            api + "admin/sites/" + siteId + "/lines",
                            token,
                            "{\"code\":\"RAB-L1\",\"name\":\"Ligne 1\"}");
            assertThat(line.statusCode()).isEqualTo(201);
            String lineId = JsonPath.read(line.body(), "$.id");
            String technicianUrl = api + "admin/accounts/" + technician;
            assertThat(
                            send(
                                            http,
                                            "PUT",
                                            technicianUrl + "/roles",
                                            token,
                                            "{\"roles\":[\"OPERATOR\",\"TECHNICIAN\"]}")
                                    .statusCode())
                    .isEqualTo(200);
            assertThat(
                            send(
                                            http,
                                            "PUT",
                                            technicianUrl + "/sites",
                                            token,
                                            "{\"siteIds\":[\"%s\",\"%s\"]}"
                                                    .formatted(siteId, siteId))
                                    .statusCode())
                    .isEqualTo(200);
            Instant after = Instant.now();

            var events = jdbc.queryForList(EVENTS);
            assertThat(events)
                    .extracting(event -> event.get("action"))
                    .containsExactly(
                            "SITE_CREATED", "LINE_CREATED", "ROLES_ASSIGNED", "SITES_ASSIGNED");
            assertThat(events)
                    .extracting(event -> event.get("resource_type"))
                    .containsExactly("SITE", "LINE", "ACCOUNT", "ACCOUNT");
            assertThat(events)
                    .extracting(event -> event.get("resource_id").toString())
                    .containsExactly(siteId, lineId, technician.toString(), technician.toString());
            assertThat(events)
                    .allSatisfy(event -> {
                        assertThat(event.get("actor_id")).isEqualTo(admin);
                        Instant occurred = ((Timestamp) event.get("occurred_at")).toInstant();
                        assertThat(occurred).isBetween(before, after);
                    });
            // Details hold the state after the change, never a secret.
            assertThat(events)
                    .extracting(event ->
                            JsonPath.<Map<String, Object>>read(
                                    event.get("details").toString(), "$"))
                    .containsExactly(
                            Map.of("code", "RAB", "name", "Usine de Rabat"),
                            Map.of("code", "RAB-L1", "name", "Ligne 1", "siteId", siteId),
                            Map.of("roles", List.of("TECHNICIAN", "OPERATOR")),
                            Map.of("siteIds", List.of(siteId)));
            assertThat(events)
                    .extracting(event -> event.get("details").toString())
                    .noneMatch(details -> details.contains(token) || details.contains("$2a$"));

            // The trail is append-only whatever the write path.
            for (String change :
                    List.of(
                            "UPDATE siyana.audit_events SET action = 'X'",
                            "DELETE FROM siyana.audit_events",
                            "TRUNCATE siyana.audit_events")) {
                assertThatThrownBy(() -> jdbc.execute(change))
                        .isInstanceOf(DataAccessException.class)
                        .hasMessageContaining("audit_events is append-only");
            }
            assertThat(count(jdbc)).isEqualTo(4);
        });
    }

    @Test
    void SOC05_accountCreationAndPasswordResetKeepTheirAuthorWithoutSecrets() throws Exception {
        run((jdbc, http, api) -> {
            UUID admin = account(jdbc, "admin@example.invalid", "ADMIN");
            account(jdbc, "manager@example.invalid", "MAINTENANCE_MANAGER");
            String token = login(http, api, "admin@example.invalid");
            String managerToken = login(http, api, "manager@example.invalid");
            String accounts = api + "admin/accounts";
            String body = "{\"email\":\"Nouveau@Example.invalid\"}";

            assertProblem(send(http, "POST", accounts, managerToken, body), 403, "ACCESS_DENIED");
            assertProblem(send(http, "POST", accounts, null, body), 401, "SESSION_REJECTED");
            assertProblem(
                    send(http, "POST", accounts, token, "{\"email\":\"manager@example.invalid\"}"),
                    409,
                    "EMAIL_TAKEN");
            assertProblem(
                    send(
                            http,
                            "POST",
                            accounts + "/" + UUID.randomUUID() + "/password-reset",
                            token,
                            null),
                    404,
                    "ACCOUNT_NOT_FOUND");
            assertThat(count(jdbc)).isZero();

            Instant before = Instant.now().truncatedTo(ChronoUnit.MICROS);
            var created = send(http, "POST", accounts, token, body);
            assertThat(created.statusCode()).isEqualTo(201);
            String accountId = JsonPath.read(created.body(), "$.id");
            String reset = accounts + "/" + accountId + "/password-reset";
            assertProblem(send(http, "POST", reset, managerToken, null), 403, "ACCESS_DENIED");
            var resetResponse = send(http, "POST", reset, token, null);
            assertThat(resetResponse.statusCode()).isEqualTo(200);
            Instant after = Instant.now();

            var events = jdbc.queryForList(EVENTS);
            assertThat(events)
                    .extracting(event -> event.get("action"))
                    .containsExactly("ACCOUNT_CREATED", "PASSWORD_RESET");
            assertThat(events)
                    .allSatisfy(event -> {
                        assertThat(event.get("actor_id")).isEqualTo(admin);
                        assertThat(event.get("resource_type")).isEqualTo("ACCOUNT");
                        assertThat(event.get("resource_id").toString()).isEqualTo(accountId);
                        Instant occurred = ((Timestamp) event.get("occurred_at")).toInstant();
                        assertThat(occurred).isBetween(before, after);
                    });
            assertThat(events)
                    .extracting(event ->
                            JsonPath.<Map<String, Object>>read(
                                    event.get("details").toString(), "$"))
                    .containsExactly(Map.of("email", "nouveau@example.invalid"), Map.of());
            String hash =
                    jdbc.queryForObject(
                            "SELECT password_hash FROM siyana.users WHERE id = CAST(? AS uuid)",
                            String.class,
                            accountId);
            List<String> secrets =
                    List.of(
                            JsonPath.read(created.body(), "$.temporaryPassword"),
                            JsonPath.read(resetResponse.body(), "$.temporaryPassword"),
                            hash,
                            token);
            assertThat(events)
                    .extracting(event -> event.get("details").toString())
                    .allSatisfy(details ->
                            assertThat(details).doesNotContain(secrets.toArray(String[]::new)));
        });
    }

    @Test
    void SOC05_refusedOrFailedChangesWriteNoEvent() throws Exception {
        run((jdbc, http, api) -> {
            UUID admin = account(jdbc, "admin@example.invalid", "ADMIN");
            account(jdbc, "manager@example.invalid", "MAINTENANCE_MANAGER");
            UUID technician = account(jdbc, "technician@example.invalid");
            UUID rabat = site(jdbc, "RAB");
            SiteIntegrationTest.line(jdbc, rabat, "RAB-L1");
            String adminToken = login(http, api, "admin@example.invalid");
            String managerToken = login(http, api, "manager@example.invalid");
            String sites = api + "admin/sites";
            String lines = sites + "/" + rabat + "/lines";
            String roles = api + "admin/accounts/" + technician + "/roles";
            String assigned = api + "admin/accounts/" + technician + "/sites";
            String valid = "{\"code\":\"N\",\"name\":\"Nom\"}";

            for (String token : Stream.of(null, managerToken).toList()) {
                int status = token == null ? 401 : 403;
                String code = token == null ? "SESSION_REJECTED" : "ACCESS_DENIED";
                assertProblem(send(http, "POST", sites, token, valid), status, code);
                assertProblem(send(http, "POST", lines, token, valid), status, code);
                assertProblem(
                        send(http, "PUT", roles, token, "{\"roles\":[\"ADMIN\"]}"), status, code);
                assertProblem(
                        send(http, "PUT", assigned, token, "{\"siteIds\":[\"" + rabat + "\"]}"),
                        status,
                        code);
            }
            for (String url : List.of(sites, lines)) {
                assertProblem(send(http, "POST", url, adminToken, "{"), 400, "INVALID_REQUEST");
            }
            assertProblem(
                    send(http, "PUT", roles, adminToken, "{\"roles\":[\"ROOT\"]}"),
                    400,
                    "INVALID_REQUEST");
            assertProblem(
                    send(http, "PUT", assigned, adminToken, "{\"siteIds\":[1]}"),
                    400,
                    "INVALID_REQUEST");
            assertProblem(
                    send(http, "POST", sites, adminToken, "{\"code\":\"RAB\",\"name\":\"Autre\"}"),
                    409,
                    "SITE_CODE_TAKEN");
            assertProblem(
                    send(
                            http,
                            "POST",
                            lines,
                            adminToken,
                            "{\"code\":\"RAB-L1\",\"name\":\"Autre\"}"),
                    409,
                    "LINE_CODE_TAKEN");
            assertProblem(
                    send(
                            http,
                            "POST",
                            sites + "/" + UUID.randomUUID() + "/lines",
                            adminToken,
                            valid),
                    404,
                    "SITE_NOT_FOUND");
            // The known site is inserted before the unknown one fails, then rolled back with it.
            assertProblem(
                    send(
                            http,
                            "PUT",
                            assigned,
                            adminToken,
                            "{\"siteIds\":[\"%s\",\"%s\"]}".formatted(rabat, UUID.randomUUID())),
                    404,
                    "SITE_NOT_FOUND");
            assertProblem(
                    send(
                            http,
                            "PUT",
                            api + "admin/accounts/" + UUID.randomUUID() + "/roles",
                            adminToken,
                            "{\"roles\":[]}"),
                    404,
                    "ACCOUNT_NOT_FOUND");
            assertProblem(
                    send(
                            http,
                            "PUT",
                            api + "admin/accounts/" + admin + "/roles",
                            adminToken,
                            "{\"roles\":[\"TECHNICIAN\"]}"),
                    409,
                    "LAST_ADMINISTRATOR");

            assertThat(count(jdbc)).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM siyana.user_sites", Integer.class))
                    .isZero();

            // A change whose event cannot be written is rolled back with it.
            jdbc.execute("ALTER TABLE siyana.audit_events ADD CHECK (action <> 'SITE_CREATED')");
            assertProblem(send(http, "POST", sites, adminToken, valid), 500, "INTERNAL_ERROR");
            assertThat(jdbc.queryForObject("SELECT count(*) FROM siyana.sites", Integer.class))
                    .isEqualTo(1);
            assertThat(count(jdbc)).isZero();
        });
    }

    @Test
    void SOC05_onlyAdministratorsReadTheTrailNewestFirstByPage() throws Exception {
        run((jdbc, http, api) -> {
            UUID admin = account(jdbc, "admin@example.invalid", "ADMIN");
            account(jdbc, "manager@example.invalid", "MAINTENANCE_MANAGER", "TECHNICIAN");
            String adminToken = login(http, api, "admin@example.invalid");
            String managerToken = login(http, api, "manager@example.invalid");
            String events = api + "admin/audit-events";

            var empty = send(http, "GET", events, adminToken, null);
            assertThat(empty.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<List<Object>>read(empty.body(), "$.items")).isEmpty();
            assertThat(JsonPath.<Object>read(empty.body(), "$.nextBefore")).isNull();

            var created =
                    send(
                            http,
                            "POST",
                            api + "admin/sites",
                            adminToken,
                            "{\"code\":\"RAB\",\"name\":\"Usine de Rabat\"}");
            String siteId = JsonPath.read(created.body(), "$.id");
            var first = send(http, "GET", events, adminToken, null);
            assertThat(first.statusCode()).isEqualTo(200);
            Map<String, Object> event = JsonPath.read(first.body(), "$.items[0]");
            assertThat(event)
                    .containsOnlyKeys(
                            "id",
                            "occurredAt",
                            "actorId",
                            "action",
                            "resourceType",
                            "resourceId",
                            "details")
                    .containsEntry("actorId", admin.toString())
                    .containsEntry("action", "SITE_CREATED")
                    .containsEntry("resourceType", "SITE")
                    .containsEntry("resourceId", siteId)
                    .containsEntry("details", Map.of("code", "RAB", "name", "Usine de Rabat"));
            Instant occurred = Instant.parse((String) event.get("occurredAt"));
            assertThat(occurred)
                    .isEqualTo(
                            jdbc.queryForObject(
                                            "SELECT occurred_at FROM siyana.audit_events",
                                            Timestamp.class)
                                    .toInstant());

            jdbc.update(
                    """
                    INSERT INTO siyana.audit_events
                        (occurred_at, actor_id, action, resource_type, resource_id, details)
                    SELECT now(), ?, 'SITE_CREATED', 'SITE', gen_random_uuid(),
                           jsonb_build_object('code', 'S' || n)
                    FROM generate_series(1, 54) AS n
                    """,
                    admin);
            List<Long> ids =
                    jdbc.queryForList(
                            "SELECT id FROM siyana.audit_events ORDER BY id DESC", Long.class);
            assertThat(ids).hasSize(55);

            var defaultPage = send(http, "GET", events, adminToken, null);
            assertThat(ids(defaultPage.body())).isEqualTo(ids.subList(0, 50));
            assertThat(JsonPath.<Number>read(defaultPage.body(), "$.nextBefore").longValue())
                    .isEqualTo(ids.get(49));

            var read = new ArrayList<Long>();
            String next = events + "?limit=20";
            while (next != null) {
                var page = send(http, "GET", next, adminToken, null);
                assertThat(page.statusCode()).isEqualTo(200);
                read.addAll(ids(page.body()));
                Number cursor = JsonPath.read(page.body(), "$.nextBefore");
                next = cursor == null ? null : events + "?limit=20&before=" + cursor;
            }
            assertThat(read).isEqualTo(ids);

            assertThat(ids(send(http, "GET", events + "?limit=100", adminToken, null).body()))
                    .isEqualTo(ids);
            var last =
                    send(
                            http,
                            "GET",
                            events + "?limit=1&before=" + ids.getLast(),
                            adminToken,
                            null);
            assertThat(ids(last.body())).isEmpty();
            assertThat(JsonPath.<Object>read(last.body(), "$.nextBefore")).isNull();
            assertThat(
                            ids(
                                    send(
                                                    http,
                                                    "GET",
                                                    events + "?before=" + Long.MAX_VALUE,
                                                    adminToken,
                                                    null)
                                            .body()))
                    .isEqualTo(ids.subList(0, 50));

            for (String query :
                    List.of(
                            "?limit=0",
                            "?limit=101",
                            "?limit=-1",
                            "?limit=+5",
                            "?limit=05",
                            "?limit=1.5",
                            "?limit=abc",
                            "?limit=",
                            "?limit=1&limit=2",
                            "?before=0",
                            "?before=-1",
                            "?before=abc",
                            "?before=",
                            "?before=9223372036854775808")) {
                assertProblem(
                        send(http, "GET", events + query, adminToken, null),
                        400,
                        "INVALID_REQUEST");
                // Parameters are only checked for administrators.
                assertProblem(
                        send(http, "GET", events + query, managerToken, null),
                        403,
                        "ACCESS_DENIED");
                assertProblem(
                        send(http, "GET", events + query, null, null), 401, "SESSION_REJECTED");
            }
            var refused = send(http, "GET", events, managerToken, null);
            assertProblem(refused, 403, "ACCESS_DENIED");
            assertThat(refused.body()).doesNotContain(siteId, "SITE_CREATED");
        });
    }

    private static List<Long> ids(String body) {
        return JsonPath.<List<Number>>read(body, "$.items[*].id").stream()
                .map(Number::longValue)
                .toList();
    }

    private static int count(JdbcTemplate jdbc) {
        return jdbc.queryForObject("SELECT count(*) FROM siyana.audit_events", Integer.class);
    }
}
