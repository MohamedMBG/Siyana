package ma.siyana.sync;

import static ma.siyana.assets.SiteIntegrationTest.account;
import static ma.siyana.assets.SiteIntegrationTest.assertProblem;
import static ma.siyana.assets.SiteIntegrationTest.assign;
import static ma.siyana.assets.SiteIntegrationTest.line;
import static ma.siyana.assets.SiteIntegrationTest.login;
import static ma.siyana.assets.SiteIntegrationTest.run;
import static ma.siyana.assets.SiteIntegrationTest.send;
import static ma.siyana.assets.SiteIntegrationTest.site;
import static ma.siyana.assets.SiteIntegrationTest.unassign;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.jayway.jsonpath.JsonPath;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class SyncFirstLoadIntegrationTest {
    private static final String DEVICES =
            """
            SELECT account_id, registered_at, last_registered_at FROM siyana.sync_devices
            WHERE device_id = ? ORDER BY account_id
            """;

    /** One site with a manager and two technicians, all logged in. */
    private record Round(
            JdbcTemplate jdbc,
            HttpClient http,
            String api,
            UUID site,
            UUID line,
            UUID technician,
            UUID colleague,
            String managerToken,
            String technicianToken,
            String colleagueToken) {
        HttpResponse<String> call(String method, String path, String token, String body)
                throws Exception {
            return send(http, method, api + path, token, body);
        }

        /** Creates an OT on the machine and plans it for the assignee, through the API. */
        String plan(UUID machine, UUID assignee, String plannedAt) throws Exception {
            var created =
                    call(
                            "POST",
                            "work-orders",
                            managerToken,
                            "{\"equipmentId\":\"%s\",\"kind\":\"CORRECTIVE\",\"priority\":\"HIGH\",\"dueAt\":\"2027-06-30T00:00:00Z\"}"
                                    .formatted(machine));
            assertThat(created.statusCode()).isEqualTo(201);
            String id = JsonPath.read(created.body(), "$.id");
            assertThat(reassign(id, assignee, plannedAt, 0).statusCode()).isEqualTo(200);
            return id;
        }

        HttpResponse<String> reassign(String id, UUID assignee, String plannedAt, long version)
                throws Exception {
            return call(
                    "PUT",
                    "work-orders/" + id + "/assignment",
                    managerToken,
                    "{\"technicianId\":\"%s\",\"plannedAt\":\"%s\",\"version\":%d}"
                            .formatted(assignee, plannedAt, version));
        }

        String bootstrap(String token) throws Exception {
            var response = call("GET", "sync/bootstrap", token, null);
            assertThat(response.statusCode()).isEqualTo(200);
            return response.body();
        }

        void status(String id, String status) {
            jdbc.update(
                    "UPDATE siyana.work_orders SET status = ? WHERE id = ?",
                    status,
                    UUID.fromString(id));
        }
    }

    private interface RoundScenario {
        void run(Round round) throws Exception;
    }

    private static void withRound(RoundScenario scenario) throws Exception {
        run((jdbc, http, api) -> {
            UUID casablanca = site(jdbc, "CAS");
            UUID line = line(jdbc, casablanca, "CAS-L1");
            UUID manager = account(jdbc, "manager@example.invalid", "MAINTENANCE_MANAGER");
            UUID technician = account(jdbc, "technician@example.invalid", "TECHNICIAN");
            UUID colleague = account(jdbc, "colleague@example.invalid", "TECHNICIAN");
            for (UUID member : List.of(manager, technician, colleague)) {
                assign(jdbc, member, casablanca);
            }
            scenario.run(
                    new Round(
                            jdbc,
                            http,
                            api,
                            casablanca,
                            line,
                            technician,
                            colleague,
                            login(http, api, "manager@example.invalid"),
                            login(http, api, "technician@example.invalid"),
                            login(http, api, "colleague@example.invalid")));
        });
    }

    private static UUID machine(
            JdbcTemplate jdbc, UUID site, UUID line, String code, String model, String serial) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                """
                INSERT INTO siyana.equipment (id, site_id, line_id, code, name, model,
                    serial_number, criticality, state, location)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'HIGH', 'OUT_OF_SERVICE', 'Atelier fictif')
                """,
                id,
                site,
                line,
                code,
                "Machine fictive " + code,
                model,
                serial);
        return id;
    }

    @Test
    void SYN01_devicesRegisterIdempotentlyPerAccount() throws Exception {
        withRound(round -> {
            var jdbc = round.jdbc();
            String device = UUID.randomUUID().toString();
            String path = "sync/devices/" + device;

            var first = round.call("PUT", path, round.technicianToken(), null);
            assertThat(first.statusCode()).isEqualTo(204);
            assertThat(first.body()).isEmpty();
            var registered = jdbc.queryForList(DEVICES, UUID.fromString(device));
            assertThat(registered).hasSize(1);
            assertThat(registered.get(0).get("account_id")).isEqualTo(round.technician());
            assertThat(registered.get(0).get("last_registered_at"))
                    .isEqualTo(registered.get(0).get("registered_at"));

            assertThat(round.call("PUT", path, round.technicianToken(), null).statusCode())
                    .isEqualTo(204);
            var repeated = jdbc.queryForList(DEVICES, UUID.fromString(device));
            assertThat(repeated).hasSize(1);
            assertThat(repeated.get(0).get("registered_at"))
                    .isEqualTo(registered.get(0).get("registered_at"));
            assertThat((Timestamp) repeated.get(0).get("last_registered_at"))
                    .isAfterOrEqualTo((Timestamp) registered.get(0).get("last_registered_at"));

            // The same device id under another account is a separate registration (MOB-07).
            assertThat(round.call("PUT", path, round.colleagueToken(), null).statusCode())
                    .isEqualTo(204);
            var accounts = jdbc.queryForList(DEVICES, UUID.fromString(device));
            assertThat(accounts)
                    .extracting(row -> row.get("account_id"))
                    .containsExactlyInAnyOrder(round.technician(), round.colleague());
            assertThat(
                            accounts.stream()
                                    .filter(row -> round.technician().equals(row.get("account_id")))
                                    .findFirst()
                                    .orElseThrow())
                    .isEqualTo(repeated.get(0));

            for (String malformed :
                    List.of(
                            "not-a-uuid",
                            "1-1-1-1-1",
                            device.replace("-", ""),
                            device + "0",
                            "%7B" + device + "%7D")) {
                assertProblem(
                        round.call(
                                "PUT", "sync/devices/" + malformed, round.technicianToken(), null),
                        400,
                        "INVALID_REQUEST");
            }
            assertThat(jdbc.queryForObject("SELECT count(*) FROM siyana.sync_devices", Long.class))
                    .isEqualTo(2L);
        });
    }

    @Test
    void NFRSEC01_deviceRegistrationNeedsATechnicianSessionWithAChangedPassword() throws Exception {
        withRound(round -> {
            String path = "sync/devices/" + UUID.randomUUID();
            for (String token : Arrays.asList("invalid", null)) {
                var refused = round.call("PUT", path, token, null);
                assertProblem(refused, 401, "SESSION_REJECTED");
                assertThat(refused.headers().firstValue("WWW-Authenticate"))
                        .contains("Bearer realm=\"siyana\"");
            }
            assertProblem(
                    round.call("PUT", "sync/devices/not-a-uuid", null, null),
                    401,
                    "SESSION_REJECTED");
            // The role is checked before the identifier is read.
            for (String refused : List.of(path, "sync/devices/not-a-uuid")) {
                assertProblem(
                        round.call("PUT", refused, round.managerToken(), null),
                        403,
                        "ACCESS_DENIED");
            }
            round.jdbc()
                    .update(
                            "UPDATE siyana.users SET must_change_password = true WHERE id = ?",
                            round.technician());
            assertProblem(
                    round.call("PUT", path, round.technicianToken(), null),
                    403,
                    "PASSWORD_CHANGE_REQUIRED");
            round.jdbc()
                    .update(
                            "UPDATE siyana.users SET enabled = false WHERE id = ?",
                            round.colleague());
            assertProblem(
                    round.call("PUT", path, round.colleagueToken(), null), 401, "SESSION_REJECTED");
            assertThat(
                            round.jdbc()
                                    .queryForObject(
                                            "SELECT count(*) FROM siyana.sync_devices", Long.class))
                    .isZero();
        });
    }

    @Test
    void NFRSEC01_registrationWaitsForRoleRevocationAndLeavesNoDevice() throws Exception {
        withRound(round -> {
            var jdbc = round.jdbc();
            UUID device = UUID.randomUUID();
            try (var pool = Executors.newSingleThreadExecutor();
                    var connection = jdbc.getDataSource().getConnection()) {
                connection.setAutoCommit(false);
                int blocker = backendPid(connection);
                try (var revoke =
                        connection.prepareStatement(
                                "DELETE FROM siyana.user_roles WHERE user_id = ? AND role = 'TECHNICIAN'")) {
                    revoke.setObject(1, round.technician());
                    assertThat(revoke.executeUpdate()).isEqualTo(1);
                }
                var response =
                        pool.submit(() ->
                                round.call(
                                        "PUT",
                                        "sync/devices/" + device,
                                        round.technicianToken(),
                                        null));
                await().atMost(Duration.ofSeconds(30))
                        .until(() ->
                                jdbc.queryForObject(
                                        """
                                        SELECT EXISTS (SELECT 1 FROM pg_stat_activity
                                        WHERE ? = ANY(pg_blocking_pids(pid)))
                                        """,
                                        Boolean.class,
                                        blocker));
                connection.commit();
                assertProblem(response.get(30, TimeUnit.SECONDS), 403, "ACCESS_DENIED");
            }
            assertThat(jdbc.queryForList(DEVICES, device)).isEmpty();
        });
    }

    private static int backendPid(Connection connection) throws SQLException {
        try (var statement = connection.createStatement();
                var result = statement.executeQuery("SELECT pg_backend_pid()")) {
            result.next();
            return result.getInt(1);
        }
    }

    @Test
    void NFRSEC01_bootstrapIsRefusedWithoutTheTechnicianRole() throws Exception {
        withRound(round -> {
            var jdbc = round.jdbc();
            UUID press = machine(jdbc, round.site(), round.line(), "A-PRESS", "Modèle P", "SN-P");
            String planned = round.plan(press, round.technician(), "2027-06-01T07:00:00Z");
            var manager = round.call("GET", "sync/bootstrap", round.managerToken(), null);
            assertProblem(manager, 403, "ACCESS_DENIED");

            // A removed role applies at once, although the OT stays planned for the account.
            String roles = "DELETE FROM siyana.user_roles WHERE user_id = ?";
            jdbc.update(roles, round.technician());
            jdbc.update(
                    "INSERT INTO siyana.user_roles (user_id, role) VALUES (?, 'OPERATOR')",
                    round.technician());
            var operator = round.call("GET", "sync/bootstrap", round.technicianToken(), null);
            assertProblem(operator, 403, "ACCESS_DENIED");
            assertThat(operator.body()).doesNotContain(planned, "SN-P");
            jdbc.update(roles, round.technician());
            assertProblem(
                    round.call("GET", "sync/bootstrap", round.technicianToken(), null),
                    403,
                    "ACCESS_DENIED");

            jdbc.update(
                    "INSERT INTO siyana.user_roles (user_id, role) VALUES (?, 'TECHNICIAN')",
                    round.technician());
            assertThat(
                            JsonPath.<List<String>>read(
                                    round.bootstrap(round.technicianToken()), "$.workOrders[*].id"))
                    .containsExactly(planned);
        });
    }

    @Test
    void MOB01_SOC02_bootstrapServesOnlyTheCallersRoundWithItsMachines() throws Exception {
        withRound(round -> {
            var jdbc = round.jdbc();
            UUID press = machine(jdbc, round.site(), round.line(), "a-press", "Modèle P", "SN-P");
            UUID pump = machine(jdbc, round.site(), round.line(), "B-PUMP", null, null);
            UUID fan = machine(jdbc, round.site(), round.line(), "C-FAN", null, null);
            String planned = round.plan(pump, round.technician(), "2027-06-02T07:00:00Z");
            String started = round.plan(press, round.technician(), "2027-06-01T07:00:00.5Z");
            round.status(started, "IN_PROGRESS");
            String waiting = round.plan(press, round.technician(), "2027-06-03T07:00:00Z");
            round.status(waiting, "WAITING_PART");
            String cancelled = round.plan(fan, round.technician(), "2027-06-01T06:00:00Z");
            round.status(cancelled, "CANCELLED");
            String colleagues = round.plan(fan, round.colleague(), "2027-06-01T07:00:00Z");
            // A new OT that still has a pilot projection, as the G2 seed created them.
            UUID unplanned = UUID.randomUUID();
            jdbc.update(
                    """
                    INSERT INTO siyana.work_orders
                        (id, site_id, equipment_id, kind, priority, due_at, created_by, created_at)
                    VALUES (?, ?, ?, 'PREVENTIVE', 'LOW', now(), ?, now())
                    """,
                    unplanned,
                    round.site(),
                    fan,
                    round.technician());
            jdbc.update(
                    "INSERT INTO siyana.sync_work_order (id, account_id, equipment_id, equipment_name) VALUES (?, ?, ?, 'Pilote')",
                    unplanned,
                    round.technician(),
                    fan);
            // An OT of a site the technician does not hold, assigned to the technician.
            UUID rabat = site(jdbc, "RAB");
            UUID rabatMachine =
                    machine(jdbc, rabat, line(jdbc, rabat, "RAB-L1"), "RAB-01", null, null);
            UUID elsewhere = UUID.randomUUID();
            jdbc.update(
                    """
                    INSERT INTO siyana.work_orders (id, site_id, equipment_id, kind, priority,
                        due_at, status, assignee_id, planned_at, created_by, created_at)
                    VALUES (?, ?, ?, 'CORRECTIVE', 'NORMAL', now(), 'PLANNED', ?, now(), ?, now())
                    """,
                    elsewhere,
                    rabat,
                    rabatMachine,
                    round.technician(),
                    round.technician());
            jdbc.update(
                    "INSERT INTO siyana.sync_work_order (id, account_id, equipment_id, equipment_name) VALUES (?, ?, ?, 'Rabat')",
                    elsewhere,
                    round.technician(),
                    rabatMachine);

            String snapshot = round.bootstrap(round.technicianToken());
            assertThat(JsonPath.<List<String>>read(snapshot, "$.workOrders[*].id"))
                    .containsExactly(started, planned, waiting);
            assertThat(JsonPath.<List<String>>read(snapshot, "$.workOrders[*].status"))
                    .containsExactly("IN_PROGRESS", "PLANNED", "WAITING_PART");
            Map<String, Object> first = JsonPath.read(snapshot, "$.workOrders[0]");
            assertThat(first)
                    .containsExactlyInAnyOrderEntriesOf(
                            Map.of(
                                    "id", started,
                                    "version", 0,
                                    "equipmentName", "Machine fictive a-press",
                                    "equipmentId", press.toString(),
                                    "kind", "CORRECTIVE",
                                    "priority", "HIGH",
                                    "status", "IN_PROGRESS",
                                    "dueAt", "2027-06-30T00:00:00Z",
                                    "plannedAt", "2027-06-01T07:00:00.5Z"));
            assertThat(JsonPath.<List<String>>read(snapshot, "$.equipment[*].id"))
                    .containsExactly(press.toString(), pump.toString());
            Map<String, Object> pressRecord = JsonPath.read(snapshot, "$.equipment[0]");
            assertThat(pressRecord)
                    .containsExactlyInAnyOrderEntriesOf(
                            Map.of(
                                    "id", press.toString(),
                                    "code", "a-press",
                                    "name", "Machine fictive a-press",
                                    "model", "Modèle P",
                                    "serialNumber", "SN-P",
                                    "criticality", "HIGH",
                                    "state", "OUT_OF_SERVICE",
                                    "location", "Atelier fictif",
                                    "siteId", round.site().toString(),
                                    "lineId", round.line().toString()));
            Map<String, Object> pumpRecord = JsonPath.read(snapshot, "$.equipment[1]");
            assertThat(pumpRecord).containsEntry("model", null).containsEntry("serialNumber", null);
            assertThat(JsonPath.<List<String>>read(snapshot, "$.workOrders[*].id"))
                    .doesNotContain(
                            cancelled, colleagues, unplanned.toString(), elsewhere.toString());

            String colleagueSnapshot = round.bootstrap(round.colleagueToken());
            assertThat(JsonPath.<List<String>>read(colleagueSnapshot, "$.workOrders[*].id"))
                    .containsExactly(colleagues);
            assertThat(JsonPath.<List<String>>read(colleagueSnapshot, "$.equipment[*].id"))
                    .containsExactly(fan.toString());

            // A reassignment moves the OT and its machine to the new technician's next load.
            assertThat(
                            round.reassign(planned, round.colleague(), "2027-06-04T07:00:00Z", 1)
                                    .statusCode())
                    .isEqualTo(200);
            String moved = round.bootstrap(round.technicianToken());
            assertThat(JsonPath.<List<String>>read(moved, "$.workOrders[*].id"))
                    .containsExactly(started, waiting);
            assertThat(JsonPath.<List<String>>read(moved, "$.equipment[*].id"))
                    .containsExactly(press.toString());
            String received = round.bootstrap(round.colleagueToken());
            assertThat(JsonPath.<List<String>>read(received, "$.workOrders[*].id"))
                    .containsExactly(colleagues, planned);
            assertThat(JsonPath.<List<String>>read(received, "$.equipment[*].id"))
                    .containsExactly(pump.toString(), fan.toString());

            // A removed site hides its OTs and machines at the next load.
            unassign(jdbc, round.technician(), round.site());
            String hidden = round.bootstrap(round.technicianToken());
            assertThat((List<?>) JsonPath.read(hidden, "$.workOrders")).isEmpty();
            assertThat((List<?>) JsonPath.read(hidden, "$.equipment")).isEmpty();
        });
    }

    @Test
    void SYN01_INT06_snapshotLimitPreservesTheLegacyNotesAllowance() throws Exception {
        withRound(round -> {
            var jdbc = round.jdbc();
            UUID press = machine(jdbc, round.site(), round.line(), "PRESS", null, null);
            plannedInBulk(jdbc, round, press, "PLANNED", 500);
            plannedInBulk(jdbc, round, press, "CANCELLED", 1);
            String full = round.bootstrap(round.technicianToken());
            assertThat((List<?>) JsonPath.read(full, "$.workOrders")).hasSize(500);
            assertThat(JsonPath.<List<String>>read(full, "$.equipment[*].id"))
                    .containsExactly(press.toString());

            plannedInBulk(jdbc, round, press, "IN_PROGRESS", 1);
            var refused = round.call("GET", "sync/bootstrap", round.technicianToken(), null);
            assertProblem(refused, 409, "SNAPSHOT_TOO_LARGE");
            assertThat(refused.body()).doesNotContain("workOrders", "equipment", "nextCursor");

            // The changes have the same limit as the work orders.
            round.status(
                    jdbc.queryForObject(
                            "SELECT id FROM siyana.work_orders WHERE status = 'IN_PROGRESS'",
                            String.class),
                    "CANCELLED");
            notesInBulk(jdbc, round, 1, 500);
            String notes = round.bootstrap(round.technicianToken());
            assertThat((List<?>) JsonPath.read(notes, "$.workOrders")).hasSize(500);
            assertThat((List<?>) JsonPath.read(notes, "$.changes")).hasSize(500);
            assertThat((Integer) JsonPath.read(notes, "$.nextCursor")).isEqualTo(500);

            String order =
                    jdbc.queryForObject(
                            "SELECT id FROM siyana.work_orders WHERE status = 'PLANNED' LIMIT 1",
                            String.class);
            round.status(order, "IN_PROGRESS");
            var report =
                    round.call(
                            "POST",
                            "sync/operations",
                            round.technicianToken(),
                            """
                            {"type":"WORK_REPORT","deviceId":"%s","operationId":"%s","workOrderId":"%s","baseVersion":0,"observedAt":"2027-06-01T08:00:00Z","diagnosis":"Fuite"}
                            """
                                    .formatted(UUID.randomUUID(), UUID.randomUUID(), order));
            assertThat(report.statusCode()).isEqualTo(200);
            String legacy = round.bootstrap(round.technicianToken());
            assertThat(JsonPath.<List<String>>read(legacy, "$.changes[*].narrative")).hasSize(500);
            assertThat(JsonPath.<List<String>>read(legacy, "$.changes[*].type")).isEmpty();
            assertThat(JsonPath.<Integer>read(legacy, "$.nextCursor")).isEqualTo(501);
            assertProblem(
                    round.call(
                            "GET",
                            "sync/bootstrap?includeWorkReports=true",
                            round.technicianToken(),
                            null),
                    409,
                    "SNAPSHOT_TOO_LARGE");
            assertProblem(
                    round.call(
                            "GET",
                            "sync/bootstrap?includeWorkReports=invalid",
                            round.technicianToken(),
                            null),
                    400,
                    "INVALID_REQUEST");

            notesInBulk(jdbc, round, 502, 502);
            var tooManyNotes = round.call("GET", "sync/bootstrap", round.technicianToken(), null);
            assertProblem(tooManyNotes, 409, "SNAPSHOT_TOO_LARGE");
            assertThat(tooManyNotes.body())
                    .doesNotContain("workOrders", "equipment", "changes", "nextCursor");
        });
    }

    @Test
    void INT06_SYN01_snapshotLimitCountsOnlyRequestedTimes() throws Exception {
        withRound(round -> {
            var jdbc = round.jdbc();
            String token = round.technicianToken();
            UUID press = machine(jdbc, round.site(), round.line(), "PRESS", null, null);
            round.plan(press, round.technician(), "2027-06-01T07:00:00Z");
            String order = round.plan(press, round.technician(), "2027-06-02T07:00:00Z");
            round.status(order, "IN_PROGRESS");
            notesInBulk(jdbc, round, 1, 499);
            var time =
                    round.call(
                            "POST",
                            "sync/operations",
                            token,
                            """
                            {"type":"WORK_TIME","deviceId":"%s","operationId":"%s","workOrderId":"%s","entryId":"%s","observedAt":"2027-06-01T10:00:00Z","startedAt":"2027-06-01T08:00:00Z","durationMinutes":60}
                            """
                                    .formatted(
                                            UUID.randomUUID(),
                                            UUID.randomUUID(),
                                            order,
                                            UUID.randomUUID()));
            assertThat(time.statusCode()).isEqualTo(200);
            String timed = "sync/bootstrap?includeWorkTimes=true";
            var full = round.call("GET", timed, token, null);
            assertThat(full.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<List<Object>>read(full.body(), "$.changes")).hasSize(500);

            notesInBulk(jdbc, round, 501, 501);
            var refused = round.call("GET", timed, token, null);
            assertProblem(refused, 409, "SNAPSHOT_TOO_LARGE");
            assertThat(refused.body()).doesNotContain("changes", "nextCursor");
            String notes = round.bootstrap(token);
            assertThat(JsonPath.<List<Object>>read(notes, "$.changes")).hasSize(500);
            assertThat(JsonPath.<Integer>read(notes, "$.nextCursor")).isEqualTo(501);
        });
    }

    @Test
    void INT06_SYN01_reportsAndTimesOfClosedOrdersLeaveTheLoadButStayInTheJournal()
            throws Exception {
        withRound(round -> {
            var jdbc = round.jdbc();
            String token = round.technicianToken();
            UUID press = machine(jdbc, round.site(), round.line(), "PRESS", null, null);
            String order = round.plan(press, round.technician(), "2027-06-01T07:00:00Z");
            round.status(order, "IN_PROGRESS");
            var report =
                    round.call(
                            "POST",
                            "sync/operations",
                            token,
                            """
                            {"type":"WORK_REPORT","deviceId":"%s","operationId":"%s","workOrderId":"%s","baseVersion":0,"observedAt":"2027-06-01T08:00:00Z","diagnosis":"Fuite"}
                            """
                                    .formatted(UUID.randomUUID(), UUID.randomUUID(), order));
            assertThat(report.statusCode()).isEqualTo(200);
            jdbc.update(
                    """
                    INSERT INTO siyana.work_time_entries (account_id, entry_id, work_order_id,
                        operation_id, device_id, started_at, ended_at, duration_minutes,
                        observed_at, received_at, revision)
                    SELECT ?, gen_random_uuid(), ?::uuid, gen_random_uuid(), gen_random_uuid(),
                        start, start + INTERVAL '1 minute', 1, now(), now(), n
                    FROM generate_series(2, 501) AS n,
                        LATERAL (SELECT TIMESTAMPTZ '2027-06-01T08:00:00Z'
                            + n * INTERVAL '1 minute' AS start) AS s
                    """,
                    round.technician(),
                    order);
            jdbc.update("UPDATE siyana.sync_clock SET revision = 501");
            String selected = "includeWorkReports=true&includeWorkTimes=true";

            // 500 times and one report: each open state counts them.
            for (String status : List.of("PLANNED", "IN_PROGRESS", "WAITING_PART")) {
                round.status(order, status);
                assertProblem(
                        round.call("GET", "sync/bootstrap?" + selected, token, null),
                        409,
                        "SNAPSHOT_TOO_LARGE");
            }

            round.status(order, "CANCELLED");
            var loaded = round.call("GET", "sync/bootstrap?" + selected, token, null);
            assertThat(loaded.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<List<Object>>read(loaded.body(), "$.changes")).isEmpty();
            assertThat(JsonPath.<Integer>read(loaded.body(), "$.nextCursor")).isEqualTo(501);

            var journal = round.call("GET", "sync/changes?limit=100&" + selected, token, null);
            assertThat(journal.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<List<Object>>read(journal.body(), "$.changes")).hasSize(100);
            assertThat(JsonPath.<String>read(journal.body(), "$.changes[0].type"))
                    .isEqualTo("WORK_REPORT");
        });
    }

    @Test
    void SYN01_noteCommittedDuringTheLoadArrivesOnceInTheNextPull() throws Exception {
        withRound(round -> {
            var jdbc = round.jdbc();
            UUID press = machine(jdbc, round.site(), round.line(), "PRESS", null, null);
            String order = round.plan(press, round.technician(), "2027-06-01T07:00:00Z");
            assertThat(note(round, order).statusCode()).isEqualTo(200);

            // The load reads the cursor and the journal, then waits on the machines while a
            // second note commits.
            HttpResponse<String> during;
            try (var pool = Executors.newSingleThreadExecutor();
                    var connection = jdbc.getDataSource().getConnection()) {
                connection.setAutoCommit(false);
                try (var lock = connection.createStatement()) {
                    lock.execute("LOCK TABLE siyana.equipment IN ACCESS EXCLUSIVE MODE");
                }
                var load =
                        CompletableFuture.supplyAsync(
                                () -> {
                                    try {
                                        return round.call(
                                                "GET",
                                                "sync/bootstrap",
                                                round.technicianToken(),
                                                null);
                                    } catch (Exception failure) {
                                        throw new CompletionException(failure);
                                    }
                                },
                                pool);
                await().atMost(Duration.ofSeconds(30))
                        .until(() ->
                                jdbc.queryForObject(
                                                """
                                                SELECT count(*) FROM pg_stat_activity
                                                WHERE datname = current_database() AND wait_event_type = 'Lock'
                                                """,
                                                Integer.class)
                                        > 0);
                assertThat(note(round, order).statusCode()).isEqualTo(200);
                connection.rollback();
                during = load.get(30, TimeUnit.SECONDS);
            }
            assertThat(during.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<List<Integer>>read(during.body(), "$.changes[*].revision"))
                    .containsExactly(1);
            assertThat((Integer) JsonPath.read(during.body(), "$.nextCursor")).isEqualTo(1);

            // The pull from the initial cursor brings the second note, and only it.
            var page = round.call("GET", "sync/changes?cursor=1", round.technicianToken(), null);
            assertThat(page.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<List<Integer>>read(page.body(), "$.changes[*].revision"))
                    .containsExactly(2);
            assertThat((Integer) JsonPath.read(page.body(), "$.nextCursor")).isEqualTo(2);
            assertThat((Boolean) JsonPath.read(page.body(), "$.hasMore")).isFalse();
        });
    }

    private static HttpResponse<String> note(Round round, String order) throws Exception {
        return round.call(
                "POST",
                "sync/operations",
                round.technicianToken(),
                """
                {"deviceId":"%s","operationId":"%s","workOrderId":"%s","baseVersion":0,
                 "observedAt":"2027-06-01T08:00:00Z","narrative":"Note fictive"}
                """
                        .formatted(UUID.randomUUID(), UUID.randomUUID(), order));
    }

    /** Inserts notes of the technician with the given revisions on one of their planned OTs. */
    private static void notesInBulk(JdbcTemplate jdbc, Round round, int first, int last) {
        jdbc.update(
                """
                INSERT INTO siyana.sync_report (revision, account_id, device_id, operation_id,
                    work_order_id, base_version, narrative, observed_at, received_at,
                    acknowledged_version)
                SELECT n, ?, gen_random_uuid(), gen_random_uuid(),
                    (SELECT id FROM siyana.work_orders WHERE status = 'PLANNED' LIMIT 1),
                    0, 'Note fictive', now(), now(), 0
                FROM generate_series(?, ?) AS n
                """,
                round.technician(),
                first,
                last);
        jdbc.update("UPDATE siyana.sync_clock SET revision = ?", last);
    }

    @Test
    void SYN01_NFRSEC01_concurrentAssignmentIsWhollyInOrOutOfTheAuthorizedSnapshot()
            throws Exception {
        withRound(round -> {
            var jdbc = round.jdbc();
            UUID press = machine(jdbc, round.site(), round.line(), "PRESS", null, null);
            UUID pump = machine(jdbc, round.site(), round.line(), "PUMP", null, null);
            String kept = round.plan(press, round.technician(), "2027-06-01T07:00:00Z");
            var created =
                    round.call(
                            "POST",
                            "work-orders",
                            round.managerToken(),
                            "{\"equipmentId\":\"%s\",\"kind\":\"PREVENTIVE\",\"priority\":\"LOW\",\"dueAt\":\"2027-06-30T00:00:00Z\"}"
                                    .formatted(pump));
            assertThat(created.statusCode()).isEqualTo(201);
            String added = JsonPath.read(created.body(), "$.id");

            // The load takes its snapshot, then waits on the journal while both plannings commit.
            HttpResponse<String> during;
            try (var pool = Executors.newSingleThreadExecutor();
                    var connection = jdbc.getDataSource().getConnection()) {
                connection.setAutoCommit(false);
                int blocker = backendPid(connection);
                try (var lock = connection.createStatement()) {
                    lock.execute("LOCK TABLE siyana.sync_report IN ACCESS EXCLUSIVE MODE");
                }
                var load =
                        CompletableFuture.supplyAsync(
                                () -> {
                                    try {
                                        return round.call(
                                                "GET",
                                                "sync/bootstrap",
                                                round.technicianToken(),
                                                null);
                                    } catch (Exception failure) {
                                        throw new CompletionException(failure);
                                    }
                                },
                                pool);
                await().atMost(Duration.ofSeconds(30))
                        .until(() ->
                                jdbc.queryForObject(
                                        """
                                        SELECT EXISTS (SELECT 1 FROM pg_stat_activity
                                        WHERE ? = ANY(pg_blocking_pids(pid)))
                                        """,
                                        Boolean.class,
                                        blocker));
                // A role read in the snapshot holds this table lock until the snapshot ends.
                assertThat(
                                jdbc.queryForObject(
                                        """
                                        SELECT EXISTS (SELECT 1 FROM pg_locks
                                        WHERE relation = 'siyana.user_roles'::regclass AND granted
                                          AND mode = 'AccessShareLock' AND ? = ANY(pg_blocking_pids(pid)))
                                        """,
                                        Boolean.class,
                                        blocker))
                        .isTrue();
                assertThat(
                                round.reassign(added, round.technician(), "2027-06-02T07:00:00Z", 0)
                                        .statusCode())
                        .isEqualTo(200);
                assertThat(
                                round.reassign(kept, round.colleague(), "2027-06-03T07:00:00Z", 1)
                                        .statusCode())
                        .isEqualTo(200);
                assertThat(
                                jdbc.update(
                                        "DELETE FROM siyana.user_roles WHERE user_id = ? AND role = 'TECHNICIAN'",
                                        round.technician()))
                        .isEqualTo(1);
                connection.rollback();
                during = load.get(30, TimeUnit.SECONDS);
            }
            assertThat(during.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<List<String>>read(during.body(), "$.workOrders[*].id"))
                    .containsExactly(kept);
            assertThat(JsonPath.<List<String>>read(during.body(), "$.equipment[*].id"))
                    .containsExactly(press.toString());

            var refused = round.call("GET", "sync/bootstrap", round.technicianToken(), null);
            assertProblem(refused, 403, "ACCESS_DENIED");
            assertThat(refused.body())
                    .doesNotContain(kept, added, press.toString(), pump.toString());

            jdbc.update(
                    "INSERT INTO siyana.user_roles (user_id, role) VALUES (?, 'TECHNICIAN')",
                    round.technician());
            String after = round.bootstrap(round.technicianToken());
            assertThat(JsonPath.<List<String>>read(after, "$.workOrders[*].id"))
                    .containsExactly(added);
            assertThat(JsonPath.<List<String>>read(after, "$.equipment[*].id"))
                    .containsExactly(pump.toString());
        });
    }

    /** Inserts OTs of the technician in the given state with their projection rows. */
    private static void plannedInBulk(
            JdbcTemplate jdbc, Round round, UUID machine, String status, int count) {
        jdbc.update(
                """
                WITH orders AS (
                    INSERT INTO siyana.work_orders (id, site_id, equipment_id, kind, priority,
                        due_at, status, assignee_id, planned_at, created_by, created_at)
                    SELECT gen_random_uuid(), ?, ?, 'CORRECTIVE', 'NORMAL', now(), ?, ?, now(), ?,
                        now()
                    FROM generate_series(1, ?)
                    RETURNING id, assignee_id, equipment_id)
                INSERT INTO siyana.sync_work_order (id, account_id, equipment_id, equipment_name)
                SELECT id, assignee_id, equipment_id, 'Machine fictive' FROM orders
                """,
                round.site(),
                machine,
                status,
                round.technician(),
                round.technician(),
                count);
    }
}
