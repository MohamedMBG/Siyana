package ma.siyana.workorders;

import static ma.siyana.assets.SiteIntegrationTest.assertProblem;
import static ma.siyana.assets.SiteIntegrationTest.assign;
import static ma.siyana.assets.SiteIntegrationTest.sendDuringDelete;
import static ma.siyana.assets.SiteIntegrationTest.sendDuringSiteRemoval;
import static ma.siyana.assets.SiteIntegrationTest.unassign;
import static ma.siyana.workorders.WorkOrderPlanningIntegrationTest.JUNE;
import static ma.siyana.workorders.WorkOrderPlanningIntegrationTest.withSite;
import static ma.siyana.workorders.WorkOrderTransitionIntegrationTest.sendDuringRoleRemoval;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jayway.jsonpath.JsonPath;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import ma.siyana.assets.SiteIntegrationTest.Request;
import ma.siyana.workorders.WorkOrderPlanningIntegrationTest.Site;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class WorkTimeIntegrationTest {
    private static final String START = "2027-06-01T08:00:00.000001Z";
    private static final String WATERMARK =
            "SELECT revision FROM siyana.sync_clock WHERE singleton";

    @Test
    void INT06_SYN02_NFRSEC01_timeEntryReplaysAndRespectsCurrentScope() throws Exception {
        withSite(site -> {
            String order = started(site, site.technician(), site.technicianToken());
            UUID entry = UUID.randomUUID();
            UUID operation = UUID.randomUUID();
            String command = command(order, entry, operation, START, 60);
            String token = site.technicianToken();
            assertProblem(post(site, site.managerToken(), command), 403, "ACCESS_DENIED");
            assertProblem(post(site, site.colleagueToken(), command), 404, "WORK_ORDER_NOT_FOUND");

            var accepted = post(site, token, command);
            assertThat(accepted.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<String>read(accepted.body(), "$.operationId"))
                    .isEqualTo(operation.toString());
            assertThat(JsonPath.<Integer>read(accepted.body(), "$.version")).isEqualTo(1);
            assertThat(post(site, token, command).body()).isEqualTo(accepted.body());
            assertProblem(
                    post(
                            site,
                            token,
                            command.replace("\"durationMinutes\":60", "\"durationMinutes\":61")),
                    409,
                    "OPERATION_ID_REUSED");
            assertProblem(
                    post(site, token, command(order, entry, UUID.randomUUID(), START, 60)),
                    409,
                    "TIME_ENTRY_ID_REUSED");
            assertProblem(
                    post(
                            site,
                            token,
                            command.replace("\"type\":\"WORK_TIME\",", "")
                                    .replace(
                                            "\"durationMinutes\":60",
                                            "\"baseVersion\":0,\"narrative\":\"Visite fictive\"")),
                    409,
                    "OPERATION_ID_REUSED");

            for (String path : List.of("sync/bootstrap", "sync/changes")) {
                var legacy = site.call("GET", path + "?includeWorkReports=true", token, null);
                assertThat(legacy.statusCode()).isEqualTo(200);
                assertThat(JsonPath.<List<Object>>read(legacy.body(), "$.changes")).isEmpty();
                var timed = site.call("GET", path + "?includeWorkTimes=true", token, null);
                assertThat(timed.statusCode()).isEqualTo(200);
                assertThat(JsonPath.<List<String>>read(timed.body(), "$.changes[*].type"))
                        .containsExactly("WORK_TIME");
                assertThat(JsonPath.<List<String>>read(timed.body(), "$.changes[*].entryId"))
                        .containsExactly(entry.toString());
                assertThat(JsonPath.<List<String>>read(timed.body(), "$.changes[*].startedAt"))
                        .containsExactly(START);
                assertThat(
                                JsonPath.<List<Integer>>read(
                                        timed.body(), "$.changes[*].durationMinutes"))
                        .containsExactly(60);
                assertThat(JsonPath.<Integer>read(timed.body(), "$.nextCursor"))
                        .isEqualTo(JsonPath.<Integer>read(legacy.body(), "$.nextCursor"));
            }
            unassign(site.jdbc(), site.technician(), site.siteId());
            assertProblem(post(site, token, command), 404, "WORK_ORDER_NOT_FOUND");
            var hidden = site.call("GET", "sync/changes?includeWorkTimes=true", token, null);
            assertThat(JsonPath.<List<Object>>read(hidden.body(), "$.changes")).isEmpty();
            assertThat(
                            site.jdbc()
                                    .queryForObject(
                                            "SELECT count(*) FROM siyana.work_time_entries",
                                            Long.class))
                    .isEqualTo(1);
        });
    }

    @Test
    void INT06_rejectsOverlapsAcrossOrdersAndAllowsAdjacentOrEmptyIntervals() throws Exception {
        withSite(site -> {
            String own = started(site, site.technician(), site.technicianToken());
            String other = started(site, site.technician(), site.technicianToken());
            String colleague = started(site, site.colleague(), site.colleagueToken());
            String token = site.technicianToken();
            assertThat(post(site, token, command(own, START, 60)).statusCode()).isEqualTo(200);
            assertProblem(
                    post(site, token, command(other, "2027-06-01T09:00:00Z", 1)),
                    409,
                    "TIME_ENTRY_OVERLAP");
            assertThat(
                            post(site, token, command(other, "2027-06-01T09:00:00.000001Z", 30))
                                    .statusCode())
                    .isEqualTo(200);
            assertThat(post(site, token, command(other, "2027-06-01T08:30:00Z", 0)).statusCode())
                    .isEqualTo(200);
            // Before, around and inside the recorded interval.
            for (String overlap :
                    List.of(
                            command(own, "2027-06-01T07:30:00Z", 31),
                            command(other, "2027-06-01T07:00:00Z", 300),
                            command(other, "2027-06-01T08:10:00Z", 10))) {
                assertProblem(post(site, token, overlap), 409, "TIME_ENTRY_OVERLAP");
            }
            // Ends when the first interval starts; then an interval around an empty one.
            for (String accepted :
                    List.of(
                            command(own, "2027-06-01T07:00:00.000001Z", 60),
                            command(own, "2027-06-01T12:00:00Z", 0),
                            command(other, "2027-06-01T11:30:00Z", 60))) {
                assertThat(post(site, token, accepted).statusCode()).isEqualTo(200);
            }
            assertThat(
                            post(site, site.colleagueToken(), command(colleague, START, 60))
                                    .statusCode())
                    .isEqualTo(200);
        });
    }

    @Test
    void INT06_databaseRefusesOverlapsThatBypassTheService() throws Exception {
        withSite(site -> {
            String order = started(site, site.technician(), site.technicianToken());
            UUID own = site.technician();
            insert(site, order, own, 1, "2027-06-01T08:00:00Z", 60);
            for (String start : List.of("2027-06-01T08:59:59.999999Z", "2027-06-01T07:30:00Z")) {
                assertThatThrownBy(() -> insert(site, order, own, 2, start, 31))
                        .isInstanceOf(DataIntegrityViolationException.class)
                        .hasMessageContaining("work_time_entries_no_overlap");
            }
            insert(site, order, own, 2, "2027-06-01T09:00:00Z", 30);
            insert(site, order, own, 3, "2027-06-01T07:00:00Z", 60);
            insert(site, order, own, 4, "2027-06-01T08:30:00Z", 0);
            insert(site, order, site.colleague(), 5, "2027-06-01T08:00:00Z", 60);
        });
    }

    private static void insert(
            Site site, String order, UUID account, long revision, String start, int minutes) {
        site.jdbc()
                .update(
                        """
                        INSERT INTO siyana.work_time_entries (account_id, entry_id, work_order_id,
                            operation_id, device_id, started_at, ended_at, duration_minutes,
                            observed_at, received_at, revision)
                        VALUES (?, gen_random_uuid(), ?::uuid, gen_random_uuid(), gen_random_uuid(),
                            ?::timestamptz, ?::timestamptz + ? * INTERVAL '1 minute', ?, now(),
                            now(), ?)
                        """,
                        account,
                        order,
                        start,
                        start,
                        minutes,
                        minutes,
                        revision);
    }

    @Test
    void INT06_SYN02_concurrentTimeEntriesAndFailedInsertKeepJournalConsistent() throws Exception {
        withSite(site -> {
            var jdbc = site.jdbc();
            String first = started(site, site.technician(), site.technicianToken());
            String second = started(site, site.technician(), site.technicianToken());
            String token = site.technicianToken();
            long watermark = jdbc.queryForObject(WATERMARK, Long.class);
            String command = command(first, "2027-06-01T07:00:00Z", 15);
            jdbc.execute(
                    "ALTER TABLE siyana.work_time_entries ADD CONSTRAINT reject_fictional_time CHECK (duration_minutes <> 15)");
            assertThat(post(site, token, command).statusCode()).isEqualTo(500);
            assertThat(jdbc.queryForObject(WATERMARK, Long.class)).isEqualTo(watermark);
            jdbc.execute(
                    "ALTER TABLE siyana.work_time_entries DROP CONSTRAINT reject_fictional_time");
            assertThat(post(site, token, command).statusCode()).isEqualTo(200);

            try (var pool = Executors.newFixedThreadPool(2)) {
                var firstWrite = pool.submit(() -> post(site, token, command(first, START, 60)));
                var secondWrite = pool.submit(() -> post(site, token, command(second, START, 60)));
                var responses =
                        List.of(
                                firstWrite.get(20, TimeUnit.SECONDS),
                                secondWrite.get(20, TimeUnit.SECONDS));
                assertThat(responses.stream().map(HttpResponse::statusCode))
                        .containsExactlyInAnyOrder(200, 409);
                assertProblem(
                        responses.stream()
                                .filter(r -> r.statusCode() == 409)
                                .findFirst()
                                .orElseThrow(),
                        409,
                        "TIME_ENTRY_OVERLAP");
            }
            assertThat(jdbc.queryForObject(WATERMARK, Long.class)).isEqualTo(watermark + 2);
        });
    }

    @Test
    void INT06_operationIdIsUniqueAcrossNotesReportsAndTimes() throws Exception {
        withSite(site -> {
            String order = started(site, site.technician(), site.technicianToken());
            String token = site.technicianToken();
            UUID device = UUID.randomUUID();
            List<Function<UUID, String>> types =
                    List.of(
                            operation ->
                                    textCommand(
                                            device, operation, order, "\"narrative\":\"Visite\""),
                            operation ->
                                    textCommand(
                                            device,
                                            operation,
                                            order,
                                            "\"type\":\"WORK_REPORT\",\"diagnosis\":\"Fuite\""),
                            operation -> command(order, UUID.randomUUID(), operation, START, 60));
            for (var type : types) {
                UUID operation = UUID.randomUUID();
                assertThat(post(site, token, type.apply(operation)).statusCode()).isEqualTo(200);
                long watermark = site.jdbc().queryForObject(WATERMARK, Long.class);
                for (var other : types) {
                    if (other != type) {
                        assertProblem(
                                post(site, token, other.apply(operation)),
                                409,
                                "OPERATION_ID_REUSED");
                    }
                }
                assertThat(site.jdbc().queryForObject(WATERMARK, Long.class)).isEqualTo(watermark);
            }
        });
    }

    @Test
    void INT06_SYN02_timeReplayReturnsItsReceiptAfterInterruption() throws Exception {
        withSite(site -> {
            String order = started(site, site.technician(), site.technicianToken());
            String token = site.technicianToken();
            assertThat(
                            site.call(
                                            "POST",
                                            "work-orders/" + order + "/wait-for-part",
                                            token,
                                            "{\"version\":2}")
                                    .statusCode())
                    .isEqualTo(200);
            UUID operation = UUID.randomUUID();
            String command = command(order, UUID.randomUUID(), operation, START, 60);
            var accepted = post(site, token, command);
            assertThat(accepted.statusCode()).isEqualTo(200);
            assertThat(
                            site.call(
                                            "POST",
                                            "work-orders/" + order + "/interrupt",
                                            site.managerToken(),
                                            "{\"version\":3,\"reason\":\"Arrêt décidé\"}")
                                    .statusCode())
                    .isEqualTo(200);

            var refused = post(site, token, command(order, "2027-06-01T12:00:00Z", 15));
            assertProblem(refused, 409, "REPORT_NOT_ALLOWED");
            assertThat(JsonPath.<String>read(refused.body(), "$.currentStatus"))
                    .isEqualTo("CANCELLED");
            assertThat(post(site, token, command).body()).isEqualTo(accepted.body());
            // Every other field of the command belongs to the receipt.
            String device = JsonPath.read(command, "$.deviceId");
            String entry = JsonPath.read(command, "$.entryId");
            String otherOrder = started(site, site.technician(), token);
            for (String changed :
                    List.of(
                            command.replace(device, UUID.randomUUID().toString()),
                            command.replace(entry, UUID.randomUUID().toString()),
                            command.replace(order, otherOrder),
                            command.replace(START, "2027-06-01T08:00:00Z"),
                            command.replace("T10:00:00Z", "T10:00:01Z"))) {
                assertThat(changed).isNotEqualTo(command);
                assertProblem(post(site, token, changed), 409, "OPERATION_ID_REUSED");
            }
            var journal = site.call("GET", "sync/changes?includeWorkTimes=true", token, null);
            assertThat(JsonPath.<List<String>>read(journal.body(), "$.changes[*].operationId"))
                    .containsExactly(operation.toString());
        });
    }

    @Test
    void INT06_NFRSEC01_timeEntryWaitsForConcurrentRemovalsAndInterruption() throws Exception {
        withSite(site -> {
            String order = started(site, site.technician(), site.technicianToken());
            var jdbc = site.jdbc();
            String token = site.technicianToken();
            long watermark = jdbc.queryForObject(WATERMARK, Long.class);
            Request save = () -> post(site, token, command(order, START, 60));

            assertProblem(
                    sendDuringSiteRemoval(jdbc, site.technician(), site.siteId(), save),
                    404,
                    "WORK_ORDER_NOT_FOUND");
            assign(jdbc, site.technician(), site.siteId());
            assertProblem(
                    sendDuringRoleRemoval(site, order, site.technician(), "TECHNICIAN", save),
                    403,
                    "ACCESS_DENIED");
            for (String path : List.of("sync/bootstrap", "sync/changes")) {
                assertProblem(
                        site.call("GET", path + "?includeWorkTimes=true", token, null),
                        403,
                        "ACCESS_DENIED");
            }
            jdbc.update(
                    "INSERT INTO siyana.user_roles (user_id, role) VALUES (?, 'TECHNICIAN')",
                    site.technician());
            assertProblem(
                    sendDuringDelete(
                            jdbc,
                            "UPDATE siyana.work_orders SET status = 'CANCELLED', version = version + 1 WHERE id = ?",
                            save,
                            UUID.fromString(order)),
                    409,
                    "REPORT_NOT_ALLOWED");
            assertThat(jdbc.queryForObject(WATERMARK, Long.class)).isEqualTo(watermark);
        });
    }

    @Test
    void INT06_SYN03_timesAreSelectedAndPagedIndependentlyOfReports() throws Exception {
        withSite(site -> {
            String order = started(site, site.technician(), site.technicianToken());
            String token = site.technicianToken();
            String report =
                    textCommand(
                            UUID.randomUUID(),
                            UUID.randomUUID(),
                            order,
                            "\"type\":\"WORK_REPORT\",\"actions\":\"Essai\"");
            assertThat(site.note(token, order).statusCode()).isEqualTo(200);
            for (String command :
                    List.of(command(order, START, 60), report, command(order, START, 0))) {
                assertThat(post(site, token, command).statusCode()).isEqualTo(200);
            }

            for (String path : List.of("sync/bootstrap?", "sync/changes?")) {
                assertThat(revisions(site, token, path)).containsExactly(1);
                assertThat(revisions(site, token, path + "includeWorkTimes=false"))
                        .containsExactly(1);
                assertThat(revisions(site, token, path + "includeWorkTimes=true"))
                        .containsExactly(1, 2, 4);
                assertThat(revisions(site, token, path + "includeWorkReports=true"))
                        .containsExactly(1, 3);
                assertThat(
                                revisions(
                                        site,
                                        token,
                                        path + "includeWorkReports=true&includeWorkTimes=true"))
                        .containsExactly(1, 2, 3, 4);
                assertThat(revisions(site, site.colleagueToken(), path + "includeWorkTimes=true"))
                        .isEmpty();
                for (String invalid : List.of("", "invalid")) {
                    assertProblem(
                            site.call("GET", path + "includeWorkTimes=" + invalid, token, null),
                            400,
                            "INVALID_REQUEST");
                }
            }
            String paged = "sync/changes?includeWorkTimes=true&limit=2&cursor=";
            assertThat(revisions(site, token, paged + 0)).containsExactly(1, 2);
            assertThat(revisions(site, token, paged + 2)).containsExactly(4);
        });
    }

    @Test
    void INT06_SYN02_concurrentRetriesOfOneTimeEntryShareOneReceipt() throws Exception {
        withSite(site -> {
            String order = started(site, site.technician(), site.technicianToken());
            String command = command(order, START, 60);
            try (var pool = Executors.newFixedThreadPool(2)) {
                var first = pool.submit(() -> post(site, site.technicianToken(), command));
                var second = pool.submit(() -> post(site, site.technicianToken(), command));
                assertThat(first.get(20, TimeUnit.SECONDS).statusCode()).isEqualTo(200);
                assertThat(second.get(20, TimeUnit.SECONDS).body())
                        .isEqualTo(first.get(20, TimeUnit.SECONDS).body());
            }
            assertThat(site.jdbc().queryForObject(WATERMARK, Long.class)).isEqualTo(1);
        });
    }

    @Test
    void INT06_timeLimitsRoundTripThroughPostgres() throws Exception {
        withSite(site -> {
            String order = started(site, site.technician(), site.technicianToken());
            String token = site.technicianToken();
            String earliest = "0001-01-01T00:00:00.000001Z";
            String latest = "9999-12-31T23:59:59.999999Z";
            for (String start : List.of(earliest, latest)) {
                String command = command(order, start, Integer.MAX_VALUE);
                var accepted = post(site, token, command);
                assertThat(accepted.statusCode()).isEqualTo(200);
                assertThat(post(site, token, command).body()).isEqualTo(accepted.body());
            }
            assertProblem(
                    post(site, token, command(order, "9999-12-31T23:59:59Z", 1)),
                    409,
                    "TIME_ENTRY_OVERLAP");
            var loaded = site.call("GET", "sync/bootstrap?includeWorkTimes=true", token, null);
            assertThat(JsonPath.<List<String>>read(loaded.body(), "$.changes[*].startedAt"))
                    .containsExactly(earliest, latest);
            assertThat(JsonPath.<List<Integer>>read(loaded.body(), "$.changes[*].durationMinutes"))
                    .containsExactly(Integer.MAX_VALUE, Integer.MAX_VALUE);
        });
    }

    @Test
    void INT06_invalidTimeAndPlannedOrderNeverAdvanceJournal() throws Exception {
        withSite(site -> {
            String order = site.create();
            assertThat(site.plan(order, site.technician(), JUNE, 0).statusCode()).isEqualTo(200);
            String token = site.technicianToken();
            long watermark = site.jdbc().queryForObject(WATERMARK, Long.class);
            var notStarted = post(site, token, command(order, START, 15));
            assertProblem(notStarted, 409, "REPORT_NOT_ALLOWED");
            assertThat(JsonPath.<String>read(notStarted.body(), "$.currentStatus"))
                    .isEqualTo("PLANNED");
            assertProblem(post(site, token, command(order, START, -1)), 400, "INVALID_OPERATION");
            assertProblem(
                    post(
                            site,
                            token,
                            command(order, START, 15)
                                    .replace("\"durationMinutes\":15", "\"durationMinutes\":1.5")),
                    400,
                    "INVALID_REQUEST");
            assertProblem(
                    post(site, token, command(order, "0000-01-01T08:00:00Z", 15)),
                    400,
                    "INVALID_OPERATION");
            String valid = command(order, START, 15);
            for (String field :
                    List.of(
                            "deviceId",
                            "operationId",
                            "workOrderId",
                            "entryId",
                            "startedAt",
                            "observedAt",
                            "durationMinutes")) {
                assertProblem(
                        post(site, token, valid.replace("\"" + field + "\"", "\"absent\"")),
                        400,
                        "INVALID_OPERATION");
            }
            for (String invalid :
                    List.of(
                            valid.replace(START, "2027-06-01T09:00:00+01:00"),
                            valid.replace(START, "2027-06-01T08:00:00.0000001Z"),
                            valid.replace(":15}", ":2147483648}"))) {
                assertProblem(post(site, token, invalid), 400, "INVALID_OPERATION");
            }
            assertProblem(
                    post(site, token, valid.replace(":15}", ":\"15\"}")), 400, "INVALID_REQUEST");
            assertThat(site.jdbc().queryForObject(WATERMARK, Long.class)).isEqualTo(watermark);
        });
    }

    private static String started(Site site, UUID technician, String token) throws Exception {
        String id = site.create();
        assertThat(site.plan(id, technician, JUNE, 0).statusCode()).isEqualTo(200);
        assertThat(
                        site.call("POST", "work-orders/" + id + "/start", token, "{\"version\":1}")
                                .statusCode())
                .isEqualTo(200);
        return id;
    }

    private static String command(String order, String start, int duration) {
        return command(order, UUID.randomUUID(), UUID.randomUUID(), start, duration);
    }

    private static String command(
            String order, UUID entry, UUID operation, String start, int duration) {
        return """
        {"type":"WORK_TIME","deviceId":"%s","operationId":"%s","workOrderId":"%s",
         "entryId":"%s","startedAt":"%s","observedAt":"2027-06-01T10:00:00Z","durationMinutes":%d}
        """
                .formatted(UUID.randomUUID(), operation, order, entry, start, duration);
    }

    private static String textCommand(UUID device, UUID operation, String order, String fields) {
        return """
        {"deviceId":"%s","operationId":"%s","workOrderId":"%s","baseVersion":0,
         "observedAt":"2027-06-01T10:00:00Z",%s}
        """
                .formatted(device, operation, order, fields);
    }

    private static List<Integer> revisions(Site site, String token, String path) throws Exception {
        var response = site.call("GET", path, token, null);
        assertThat(response.statusCode()).isEqualTo(200);
        return JsonPath.read(response.body(), "$.changes[*].revision");
    }

    private static HttpResponse<String> post(Site site, String token, String command)
            throws Exception {
        return site.call("POST", "sync/operations", token, command);
    }
}
