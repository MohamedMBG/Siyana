package ma.siyana.sync;

import static ma.siyana.assets.SiteIntegrationTest.account;
import static ma.siyana.assets.SiteIntegrationTest.assertProblem;
import static ma.siyana.assets.SiteIntegrationTest.assign;
import static ma.siyana.assets.SiteIntegrationTest.equipment;
import static ma.siyana.assets.SiteIntegrationTest.line;
import static ma.siyana.assets.SiteIntegrationTest.run;
import static ma.siyana.assets.SiteIntegrationTest.send;
import static ma.siyana.assets.SiteIntegrationTest.sendDuringSiteRemoval;
import static ma.siyana.assets.SiteIntegrationTest.site;
import static ma.siyana.assets.SiteIntegrationTest.unassign;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jayway.jsonpath.JsonPath;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import ma.siyana.SiyanaBackendApplication;
import ma.siyana.assets.SiteIntegrationTest;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

class SyncIntegrationTest {
    @Test
    void SYN02_additiveNotesPreserveVersionTimestampsAndOriginalReceipt() throws Exception {
        String dbName = "sync_test_" + UUID.randomUUID().toString().replace("-", "");
        String base = "jdbc:postgresql://127.0.0.1:54329/";
        var admin =
                new JdbcTemplate(
                        new DriverManagerDataSource(base + "postgres", "siyana", "siyana-test"));
        admin.execute("create database " + dbName);

        try (var context = startBackend(base + dbName);
                var http = HttpClient.newHttpClient()) {
            String url =
                    "http://127.0.0.1:"
                            + ((WebServerApplicationContext) context).getWebServer().getPort()
                            + "/api/v1";
            var jdbc = context.getBean(JdbcTemplate.class);

            UUID site = site(jdbc, "CAS");
            UUID equipment = equipment(jdbc, site, line(jdbc, site, "CAS-L1"));
            UUID order = UUID.randomUUID();
            UUID owner = UUID.randomUUID();
            UUID other = UUID.randomUUID();
            UUID device = UUID.randomUUID();
            UUID operation = UUID.randomUUID();
            String password = UUID.randomUUID().toString();
            String hash = new BCryptPasswordEncoder().encode(password);
            jdbc.update(
                    "insert into siyana.users (id, email, password_hash) values (?, ?, ?), (?, ?, ?)",
                    owner,
                    "owner@example.invalid",
                    hash,
                    other,
                    "other@example.invalid",
                    hash);
            jdbc.update(
                    "insert into siyana.user_roles (user_id, role) values (?, 'TECHNICIAN'), (?, 'TECHNICIAN')",
                    owner,
                    other);
            assign(jdbc, owner, site);
            assign(jdbc, other, site);
            workOrder(jdbc, order, site, equipment, owner);
            jdbc.update(
                    "insert into siyana.sync_work_order (id, account_id, equipment_id, equipment_name, version) values (?, ?, ?, ?, 3)",
                    order,
                    owner,
                    equipment,
                    "Fictional pump");
            String token = login(http, url, "owner@example.invalid", password);
            String otherToken = login(http, url, "other@example.invalid", password);
            var lowercaseBearer =
                    getWithAuthorization(http, url + "/sync/bootstrap", "bearer  " + token);
            assertThat(lowercaseBearer.statusCode()).isEqualTo(200);
            for (String path : List.of("/equipment", "/sync/bootstrap", "/sync/changes")) {
                var denied = get(http, url + path, "invalid");
                assertThat(denied.statusCode()).isEqualTo(401);
                assertThat(denied.headers().firstValue("WWW-Authenticate"))
                        .contains("Bearer realm=\"siyana\"");
                assertThat((String) JsonPath.read(denied.body(), "$.code"))
                        .isEqualTo("SESSION_REJECTED");
            }
            assertThat(
                            (List<?>)
                                    JsonPath.read(
                                            get(http, url + "/equipment", otherToken).body(), "$"))
                    .isEmpty();
            // The later name sorts first, so the contract rule differs from insertion order.
            UUID mainPumpOrder = UUID.randomUUID();
            workOrder(jdbc, mainPumpOrder, site, equipment, owner);
            jdbc.update(
                    "insert into siyana.sync_work_order (id, account_id, equipment_id, equipment_name, version) values (?, ?, ?, ?, 0)",
                    mainPumpOrder,
                    owner,
                    equipment,
                    "Fictional main pump");
            var owned = get(http, url + "/equipment", token);
            assertThat(owned.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<List<String>>read(owned.body(), "$[*].id"))
                    .containsExactly(equipment.toString());
            assertThat((String) JsonPath.read(owned.body(), "$[0].name"))
                    .isEqualTo("Fictional main pump");
            var snapshot = get(http, url + "/sync/bootstrap", otherToken);
            assertThat((List<?>) JsonPath.read(snapshot.body(), "$.workOrders")).isEmpty();
            String observedAt = "2026-12-14T14:30:00.123456Z";
            String json =
                    """
                    {"deviceId":"%s","operationId":"%s","workOrderId":"%s","baseVersion":0,"observedAt":"%s","narrative":"Fictional visit"}
                    """
                            .formatted(device, operation, order, observedAt);
            var unreadableCommand =
                    post(
                            http,
                            url + "/sync/operations",
                            token,
                            json.replace(device.toString(), "invalid"));
            assertThat(unreadableCommand.statusCode()).isEqualTo(400);
            assertThat((String) JsonPath.read(unreadableCommand.body(), "$.code"))
                    .isEqualTo("INVALID_REQUEST");
            for (String wrongType :
                    List.of(
                            json.replace("\"baseVersion\":0", "\"baseVersion\":0.5"),
                            json.replace("\"baseVersion\":0", "\"baseVersion\":\"0\""),
                            json.replace(
                                    "\"baseVersion\":0", "\"baseVersion\":9223372036854775808"),
                            json.replace("\"Fictional visit\"", "123"))) {
                var rejected = post(http, url + "/sync/operations", token, wrongType);
                assertThat(rejected.statusCode()).isEqualTo(400);
                assertThat((String) JsonPath.read(rejected.body(), "$.code"))
                        .isEqualTo("INVALID_REQUEST");
            }
            for (String query : List.of("cursor=invalid", "cursor=0x0", "limit=1%200", "limit=")) {
                var unreadablePage = get(http, url + "/sync/changes?" + query, token);
                assertThat(unreadablePage.statusCode()).isEqualTo(400);
                assertThat((String) JsonPath.read(unreadablePage.body(), "$.code"))
                        .isEqualTo("INVALID_REQUEST");
            }
            var wideLimit = get(http, url + "/sync/changes?limit=2147483648", token);
            assertThat(wideLimit.statusCode()).isEqualTo(400);
            assertThat((String) JsonPath.read(wideLimit.body(), "$.code"))
                    .isEqualTo("INVALID_CURSOR_OR_LIMIT");
            var missingDate =
                    post(
                            http,
                            url + "/sync/operations",
                            token,
                            json.replace("\"observedAt\":\"" + observedAt + "\",", ""));
            assertThat(missingDate.statusCode()).isEqualTo(400);
            assertThat((String) JsonPath.read(missingDate.body(), "$.code"))
                    .isEqualTo("INVALID_OPERATION");
            var malformedDate =
                    post(
                            http,
                            url + "/sync/operations",
                            token,
                            json.replace(observedAt, "2026-02-30T14:30:00Z"));
            assertThat(malformedDate.statusCode()).isEqualTo(400);
            jdbc.execute(
                    """
                    alter table siyana.sync_report add constraint reject_test_note
                    check (narrative <> 'Fictional visit')
                    """);
            assertThat(post(http, url + "/sync/operations", token, json).statusCode())
                    .isEqualTo(500);
            assertThat(
                            (Integer)
                                    JsonPath.read(
                                            get(http, url + "/sync/changes", token).body(),
                                            "$.nextCursor"))
                    .isZero();
            jdbc.execute("alter table siyana.sync_report drop constraint reject_test_note");

            Instant before = Instant.now();
            var firstSend =
                    http.sendAsync(
                            operationRequest(url + "/sync/operations", token, json),
                            HttpResponse.BodyHandlers.ofString());
            var overlappingSend = post(http, url + "/sync/operations", token, json);
            var first = firstSend.get(10, TimeUnit.SECONDS);
            Instant after = Instant.now();
            String firstPage = get(http, url + "/sync/changes", token).body();
            // The first acknowledgement is lost on the client; the same body is sent again.
            var second = post(http, url + "/sync/operations", token, json);
            assertThat(first.statusCode()).isEqualTo(200);
            assertThat(second.statusCode()).isEqualTo(200);
            assertThat(overlappingSend.statusCode()).isEqualTo(200);
            assertThat(overlappingSend.body()).isEqualTo(first.body());
            assertThat(second.body()).isEqualTo(first.body());
            assertThat((Integer) JsonPath.read(first.body(), "$.version")).isEqualTo(3);
            assertThat(jdbc.queryForObject("select count(*) from siyana.sync_report", Long.class))
                    .isEqualTo(1L);
            assertThat((List<?>) JsonPath.read(firstPage, "$.changes")).hasSize(1);
            assertThat((String) JsonPath.read(firstPage, "$.changes[0].observedAt"))
                    .isEqualTo(observedAt);
            Instant receivedAt = Instant.parse(JsonPath.read(firstPage, "$.changes[0].receivedAt"));
            assertThat(receivedAt).isBetween(before, after);
            assertThat(get(http, url + "/sync/changes", token).body()).isEqualTo(firstPage);
            for (String changed :
                    List.of(
                            json.replace("Fictional visit", "Different text"),
                            json.replace(observedAt, "2026-12-14T14:31:00.123456Z"),
                            json.replace("\"baseVersion\":0", "\"baseVersion\":1"))) {
                var reused = post(http, url + "/sync/operations", token, changed);
                assertThat(reused.statusCode()).isEqualTo(409);
                assertThat((String) JsonPath.read(reused.body(), "$.code"))
                        .isEqualTo("OPERATION_ID_REUSED");
            }
            var deniedOrder = post(http, url + "/sync/operations", otherToken, json);
            assertThat(deniedOrder.statusCode()).isEqualTo(404);
            assertThat((String) JsonPath.read(deniedOrder.body(), "$.code"))
                    .isEqualTo("WORK_ORDER_NOT_FOUND");
            var invalid = get(http, url + "/sync/changes?cursor=2", token);
            assertThat(invalid.statusCode()).isEqualTo(400);
            assertThat((String) JsonPath.read(invalid.body(), "$.code"))
                    .isEqualTo("INVALID_CURSOR_OR_LIMIT");
            String next = json.replace(operation.toString(), UUID.randomUUID().toString());
            String emoji = new String(Character.toChars(0x1F527));
            String maxNarrative = emoji.repeat(4000);
            for (String narrative :
                    List.of("A\\u0000B", "\\ud800", "\\udc00", maxNarrative + emoji)) {
                var rejected =
                        post(
                                http,
                                url + "/sync/operations",
                                token,
                                next.replace("Fictional visit", narrative));
                assertThat(rejected.statusCode()).isEqualTo(400);
                assertThat((String) JsonPath.read(rejected.body(), "$.code"))
                        .isEqualTo("INVALID_OPERATION");
            }
            var nextAck =
                    post(
                            http,
                            url + "/sync/operations",
                            token,
                            next.replace("Fictional visit", maxNarrative));
            assertThat(nextAck.statusCode()).isEqualTo(200);
            assertThat((Integer) JsonPath.read(nextAck.body(), "$.version")).isEqualTo(3);
            assertThat(
                            jdbc.queryForObject(
                                    "select version from siyana.sync_work_order where id = ?",
                                    Long.class,
                                    order))
                    .isEqualTo(3L);
            jdbc.update("update siyana.sync_work_order set version = 4 where id = ?", order);
            assertThat(post(http, url + "/sync/operations", token, json).body())
                    .isEqualTo(first.body());
            String page = get(http, url + "/sync/changes?limit=1", token).body();
            assertThat((Boolean) JsonPath.read(page, "$.hasMore")).isTrue();
            assertThat((Integer) JsonPath.read(page, "$.nextCursor")).isEqualTo(1);
            String last = get(http, url + "/sync/changes?cursor=1&limit=1", token).body();
            assertThat((Boolean) JsonPath.read(last, "$.hasMore")).isFalse();
            assertThat((Integer) JsonPath.read(last, "$.nextCursor")).isEqualTo(2);
            assertThat((String) JsonPath.read(last, "$.changes[0].narrative"))
                    .isEqualTo(maxNarrative);
            var bootstrap = get(http, url + "/sync/bootstrap", token);
            assertThat(bootstrap.statusCode()).isEqualTo(200);
            assertThat((Integer) JsonPath.read(bootstrap.body(), "$.nextCursor")).isEqualTo(2);
            assertThat((List<?>) JsonPath.read(bootstrap.body(), "$.changes")).hasSize(2);
            var differentDevice = json.replace(device.toString(), UUID.randomUUID().toString());
            assertThat(post(http, url + "/sync/operations", token, differentDevice).statusCode())
                    .isEqualTo(409);
            String hidden = get(http, url + "/sync/changes", otherToken).body();
            assertThat((List<?>) JsonPath.read(hidden, "$.changes")).isEmpty();
            assertThat((Integer) JsonPath.read(hidden, "$.nextCursor")).isEqualTo(2);
            UUID otherOrder = UUID.randomUUID();
            workOrder(jdbc, otherOrder, site, equipment, other);
            jdbc.update(
                    "insert into siyana.sync_work_order (id, account_id, equipment_id, equipment_name) values (?, ?, ?, ?)",
                    otherOrder,
                    other,
                    equipment,
                    "A different account's pump");
            var otherAck =
                    post(
                            http,
                            url + "/sync/operations",
                            otherToken,
                            json.replace(order.toString(), otherOrder.toString()));
            assertThat(otherAck.statusCode()).isEqualTo(200);
            assertThat((Integer) JsonPath.read(otherAck.body(), "$.revision")).isEqualTo(3);
            String fullLastPage = get(http, url + "/sync/changes?cursor=1&limit=1", token).body();
            assertThat((Boolean) JsonPath.read(fullLastPage, "$.hasMore")).isFalse();
            assertThat((Integer) JsonPath.read(fullLastPage, "$.nextCursor")).isEqualTo(3);
            assertThat(JsonPath.<List<Integer>>read(fullLastPage, "$.changes[*].revision"))
                    .containsExactly(2);
            assertThat(get(http, url + "/equipment", token).body()).isEqualTo(owned.body());
            jdbc.update(
                    "update siyana.sync_work_order set account_id = ? where id = ?", other, order);
            assertThat(post(http, url + "/sync/operations", token, json).statusCode())
                    .isEqualTo(404);
            String reassigned = get(http, url + "/sync/changes", otherToken).body();
            assertThat(JsonPath.<List<Integer>>read(reassigned, "$.changes[*].revision"))
                    .containsExactly(3);
            jdbc.update("update siyana.users set enabled = false where id = ?", owner);
            assertThat(post(http, url + "/sync/operations", token, json).statusCode())
                    .isEqualTo(401);
        } finally {
            admin.execute("drop database " + dbName);
        }
    }

    @Test
    void SYN02_migrationPreservesLegacyReceiptForRetry() {
        String dbName = "sync_migration_test_" + UUID.randomUUID().toString().replace("-", "");
        String base = "jdbc:postgresql://127.0.0.1:54329/";
        var admin =
                new JdbcTemplate(
                        new DriverManagerDataSource(base + "postgres", "siyana", "siyana-test"));
        admin.execute("create database " + dbName);
        var dataSource = new DriverManagerDataSource(base + dbName, "siyana", "siyana-test");
        try {
            Flyway.configure()
                    .dataSource(dataSource)
                    .defaultSchema("public")
                    .target("3")
                    .load()
                    .migrate();
            var jdbc = JdbcClient.create(dataSource);
            UUID owner = UUID.randomUUID();
            UUID device = UUID.randomUUID();
            UUID operation = UUID.randomUUID();
            UUID order = UUID.randomUUID();
            jdbc.sql("insert into siyana.users (id, email, password_hash) values (?, ?, ?)")
                    .params(
                            owner,
                            "legacy@example.invalid",
                            new BCryptPasswordEncoder().encode(UUID.randomUUID().toString()))
                    .update();
            jdbc.sql(
                            """
                            insert into siyana.sync_work_order (id, account_id, equipment_id, equipment_name, version)
                            values (?, ?, ?, 'Fictional pump', 9)
                            """)
                    .params(order, owner, UUID.randomUUID())
                    .update();
            jdbc.sql(
                            """
                            insert into siyana.sync_report
                                (revision, account_id, device_id, operation_id, work_order_id, base_version, narrative)
                            values (1, ?, ?, ?, ?, 3, 'Historical note')
                            """)
                    .params(owner, device, operation, order)
                    .update();
            jdbc.sql("update siyana.sync_clock set revision = 1 where singleton").update();

            Flyway.configure().dataSource(dataSource).defaultSchema("public").load().migrate();
            jdbc.sql("insert into siyana.user_roles (user_id, role) values (?, 'TECHNICIAN')")
                    .param(owner)
                    .update();
            try (var context = startBackend(base + dbName)) {
                verifyLegacyReceipt(
                        context.getBean(SyncService.class),
                        dataSource,
                        owner,
                        device,
                        operation,
                        order);
            }
        } finally {
            admin.execute("drop database " + dbName);
        }
    }

    private static void verifyLegacyReceipt(
            SyncService sync,
            DriverManagerDataSource dataSource,
            UUID owner,
            UUID device,
            UUID operation,
            UUID order) {
        var jdbc = JdbcClient.create(dataSource);
        var command =
                new SyncService.Operation(device, operation, order, 3L, null, "Historical note");
        // V7 keeps the G2 row without an OT, outside every site scope (SOC-02).
        assertThatThrownBy(() -> sync.submit(owner, command))
                .isInstanceOfSatisfying(
                        ResponseStatusException.class,
                        refused ->
                                assertThat(refused.getReason()).isEqualTo("WORK_ORDER_NOT_FOUND"));
        var bootstrap = sync.bootstrap(owner, false, false);
        assertThat(bootstrap.workOrders()).isEmpty();
        assertThat(bootstrap.equipment()).isEmpty();
        assertThat(sync.changes(owner, 0, 50, false, false).changes()).isEmpty();
        assertThat(sync.equipment(owner)).isEmpty();
        assertThat(jdbc.sql("select count(*) from siyana.sync_report").query(Long.class).single())
                .isEqualTo(1L);

        var template = new JdbcTemplate(dataSource);
        UUID site = site(template, "CAS");
        UUID machine = equipment(template, site, line(template, site, "CAS-L1"));
        workOrder(template, order, site, machine, owner);
        assign(template, owner, site);
        assertThat(sync.submit(owner, command)).isEqualTo(new SyncService.Ack(operation, 1, 4));
        assertThat(sync.changes(owner, 0, 50, false, false).changes())
                .containsExactly(
                        new SyncService.Change(
                                1,
                                operation,
                                order,
                                4,
                                "Historical note",
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null));
    }

    private static ConfigurableApplicationContext startBackend(String url) {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return SpringApplication.run(
                SiyanaBackendApplication.class,
                "--server.address=127.0.0.1",
                "--server.port=0",
                "--spring.datasource.url=" + url,
                "--spring.datasource.username=siyana",
                "--spring.datasource.password=siyana-test",
                "--siyana.auth.signing-key=" + Base64.getEncoder().encodeToString(key));
    }

    @Test
    void SOC02_syncServesOnlyWorkOrdersOfTheTechniciansSites() throws Exception {
        run((jdbc, http, api) -> {
            UUID site = site(jdbc, "CAS");
            UUID machine = equipment(jdbc, site, line(jdbc, site, "CAS-L1"));
            UUID technician = account(jdbc, "technician@example.invalid", "TECHNICIAN");
            assign(jdbc, technician, site);
            String token = SiteIntegrationTest.login(http, api, "technician@example.invalid");
            UUID order = UUID.randomUUID();
            workOrder(jdbc, order, site, machine, technician);
            jdbc.update(
                    "insert into siyana.sync_work_order (id, account_id, equipment_id, equipment_name) values (?, ?, ?, ?)",
                    order,
                    technician,
                    machine,
                    "Fictional press");
            String note =
                    """
                    {"deviceId":"%s","operationId":"%s","workOrderId":"%s","baseVersion":0,"observedAt":"2026-12-24T09:00:00Z","narrative":"Fictional check"}
                    """
                            .formatted(UUID.randomUUID(), UUID.randomUUID(), order);
            String operations = api + "sync/operations";
            String bootstrap = api + "sync/bootstrap";
            String changes = api + "sync/changes";
            String equipmentList = api + "equipment";

            var ack = send(http, "POST", operations, token, note);
            assertThat(ack.statusCode()).isEqualTo(200);
            var visible = send(http, "GET", bootstrap, token, null).body();
            assertThat(JsonPath.<List<String>>read(visible, "$.workOrders[*].id"))
                    .containsExactly(order.toString());
            assertThat(JsonPath.<List<String>>read(visible, "$.changes[*].narrative"))
                    .containsExactly("Fictional check");
            assertThat(
                            JsonPath.<List<Integer>>read(
                                    send(http, "GET", changes, token, null).body(),
                                    "$.changes[*].revision"))
                    .containsExactly(1);
            assertThat(
                            JsonPath.<List<String>>read(
                                    send(http, "GET", equipmentList, token, null).body(),
                                    "$[*].id"))
                    .containsExactly(machine.toString());

            // Assignments are read on every request: a removed site hides its OT and notes at once.
            unassign(jdbc, technician, site);
            var hidden = send(http, "GET", bootstrap, token, null).body();
            assertThat((List<?>) JsonPath.read(hidden, "$.workOrders")).isEmpty();
            assertThat((List<?>) JsonPath.read(hidden, "$.changes")).isEmpty();
            assertThat((Integer) JsonPath.read(hidden, "$.nextCursor")).isEqualTo(1);
            var page = send(http, "GET", changes, token, null).body();
            assertThat((List<?>) JsonPath.read(page, "$.changes")).isEmpty();
            assertThat((Integer) JsonPath.read(page, "$.nextCursor")).isEqualTo(1);
            assertThat(
                            (List<?>)
                                    JsonPath.read(
                                            send(http, "GET", equipmentList, token, null).body(),
                                            "$"))
                    .isEmpty();
            String fresh =
                    note.replaceFirst(
                            "\"operationId\":\"[^\"]+\"",
                            "\"operationId\":\"" + UUID.randomUUID() + "\"");
            for (String refused : List.of(note, fresh)) {
                assertProblem(
                        send(http, "POST", operations, token, refused),
                        404,
                        "WORK_ORDER_NOT_FOUND");
            }
            assertThat(jdbc.queryForObject("select count(*) from siyana.sync_report", Long.class))
                    .isEqualTo(1L);
            assertThat(jdbc.queryForObject("select revision from siyana.sync_clock", Long.class))
                    .isEqualTo(1L);

            assign(jdbc, technician, site);
            assertThat(send(http, "GET", bootstrap, token, null).body()).isEqualTo(visible);
            assertThat(send(http, "POST", operations, token, note).body()).isEqualTo(ack.body());

            // A note that meets an uncommitted site removal waits for it, then is refused.
            assertProblem(
                    sendDuringSiteRemoval(
                            jdbc,
                            technician,
                            site,
                            () -> send(http, "POST", operations, token, fresh)),
                    404,
                    "WORK_ORDER_NOT_FOUND");
            assertThat(jdbc.queryForObject("select count(*) from siyana.sync_report", Long.class))
                    .isEqualTo(1L);
            assertThat(jdbc.queryForObject("select revision from siyana.sync_clock", Long.class))
                    .isEqualTo(1L);
            assign(jdbc, technician, site);
            var accepted = send(http, "POST", operations, token, fresh);
            assertThat(accepted.statusCode()).isEqualTo(200);
            assertThat((Integer) JsonPath.read(accepted.body(), "$.revision")).isEqualTo(2);
        });
    }

    /** The OT, planned for its technician, that a pilot row with the same id projects. */
    static void workOrder(
            JdbcTemplate jdbc, UUID order, UUID site, UUID equipment, UUID technician) {
        jdbc.update(
                """
                insert into siyana.work_orders (id, site_id, equipment_id, kind, priority, due_at,
                    status, assignee_id, planned_at, created_by, created_at)
                values (?, ?, ?, 'CORRECTIVE', 'NORMAL', now(), 'PLANNED', ?, now(), ?, now())
                """,
                order,
                site,
                equipment,
                technician,
                technician);
    }

    private static String login(HttpClient http, String url, String email, String password)
            throws Exception {
        var request =
                HttpRequest.newBuilder(URI.create(url + "/auth/login"))
                        .header("X-Siyana-Client", "mobile")
                        .header("Content-Type", "application/json")
                        .POST(
                                HttpRequest.BodyPublishers.ofString(
                                        """
                                        {"email":"%s","password":"%s"}
                                        """
                                                .formatted(email, password)))
                        .build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        return JsonPath.read(response.body(), "$.accessToken");
    }

    private static HttpResponse<String> post(HttpClient http, String url, String token, String json)
            throws Exception {
        return http.send(operationRequest(url, token, json), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpRequest operationRequest(String url, String token, String json) {
        return HttpRequest.newBuilder(URI.create(url))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
    }

    private static HttpResponse<String> get(HttpClient http, String url, String token)
            throws Exception {
        return getWithAuthorization(http, url, "Bearer " + token);
    }

    private static HttpResponse<String> getWithAuthorization(
            HttpClient http, String url, String authorization) throws Exception {
        return http.send(
                HttpRequest.newBuilder(URI.create(url))
                        .header("Authorization", authorization)
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
