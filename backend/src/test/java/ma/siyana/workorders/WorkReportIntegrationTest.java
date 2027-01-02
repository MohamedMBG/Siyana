package ma.siyana.workorders;

import static ma.siyana.assets.SiteIntegrationTest.account;
import static ma.siyana.assets.SiteIntegrationTest.assertProblem;
import static ma.siyana.assets.SiteIntegrationTest.assign;
import static ma.siyana.assets.SiteIntegrationTest.login;
import static ma.siyana.assets.SiteIntegrationTest.sendDuringDelete;
import static ma.siyana.assets.SiteIntegrationTest.sendDuringSiteRemoval;
import static ma.siyana.assets.SiteIntegrationTest.site;
import static ma.siyana.assets.SiteIntegrationTest.unassign;
import static ma.siyana.workorders.WorkOrderPlanningIntegrationTest.JUNE;
import static ma.siyana.workorders.WorkOrderPlanningIntegrationTest.withSite;
import static ma.siyana.workorders.WorkOrderTransitionIntegrationTest.sendDuringRoleRemoval;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.jayway.jsonpath.JsonPath;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import ma.siyana.assets.SiteIntegrationTest.Request;
import ma.siyana.identity.Accounts;
import ma.siyana.workorders.WorkOrderPlanningIntegrationTest.Site;
import org.junit.jupiter.api.Test;

class WorkReportIntegrationTest {
    private static final String OBSERVED = "2027-06-01T08:15:00.123456Z";
    private static final String REPORT =
            "SELECT diagnosis, actions, version, revision FROM siyana.work_reports WHERE work_order_id = ?";
    private static final String WATERMARK =
            "SELECT revision FROM siyana.sync_clock WHERE singleton";

    private static String command(
            UUID device, UUID operation, String order, long base, String body) {
        return """
        {"type":"WORK_REPORT","deviceId":"%s","operationId":"%s","workOrderId":"%s","baseVersion":%d,"observedAt":"%s",%s}
        """
                .formatted(device, operation, order, base, OBSERVED, body);
    }

    private static HttpResponse<String> report(
            Site site,
            String token,
            UUID device,
            UUID operation,
            String order,
            long base,
            String body)
            throws Exception {
        return site.call(
                "POST", "sync/operations", token, command(device, operation, order, base, body));
    }

    private static HttpResponse<String> report(Site site, String order, long base, String body)
            throws Exception {
        return report(
                site,
                site.technicianToken(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                order,
                base,
                body);
    }

    /** Plans the OT for the technician and starts it, so it accepts a report. */
    private static String started(Site site) throws Exception {
        String id = site.create();
        assertThat(site.plan(id, site.technician(), JUNE, 0).statusCode()).isEqualTo(200);
        assertThat(
                        transition(site, site.technicianToken(), id, "start", "{\"version\":1}")
                                .statusCode())
                .isEqualTo(200);
        return id;
    }

    private static HttpResponse<String> transition(
            Site site, String token, String id, String command, String body) throws Exception {
        return site.call("POST", "work-orders/" + id + "/" + command, token, body);
    }

    private static HttpResponse<String> reports(Site site, String token, String id)
            throws Exception {
        return site.call("GET", "work-orders/" + id + "/reports", token, null);
    }

    private static List<Map<String, Object>> reportChanges(Site site) throws Exception {
        List<Map<String, Object>> changes =
                JsonPath.read(
                        site.call(
                                        "GET",
                                        "sync/changes?includeWorkReports=true",
                                        site.technicianToken(),
                                        null)
                                .body(),
                        "$.changes[?(@.type == 'WORK_REPORT')]");
        return changes;
    }

    @Test
    void INT06_SYN03_reportChangesKeepEveryRevisionAndReplayTheirReceipts() throws Exception {
        withSite(site -> {
            String id = started(site);
            assertThat(site.note(site.technicianToken(), id).statusCode()).isEqualTo(200);
            UUID device = UUID.randomUUID();
            UUID first = UUID.randomUUID();
            String body = "\"diagnosis\":\"Capteur encrassé\\nCâble usé\",\"actions\":null";
            Instant before = Instant.now().truncatedTo(ChronoUnit.MICROS);
            var created = report(site, site.technicianToken(), device, first, id, 0, body);
            assertThat(created.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<String>read(created.body(), "$.operationId"))
                    .isEqualTo(first.toString());
            assertThat(JsonPath.<Integer>read(created.body(), "$.version")).isEqualTo(1);
            int firstRevision = JsonPath.read(created.body(), "$.revision");

            var page =
                    site.call(
                            "GET",
                            "sync/changes?limit=1&includeWorkReports=true",
                            site.technicianToken(),
                            null);
            assertThat(JsonPath.<Boolean>read(page.body(), "$.hasMore")).isTrue();
            int cursor = JsonPath.read(page.body(), "$.nextCursor");
            assertThat(cursor).isLessThan(firstRevision);

            var read = reports(site, site.managerToken(), id);
            assertThat(read.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<String>read(read.body(), "$[0].technicianId"))
                    .isEqualTo(site.technician().toString());
            assertThat(JsonPath.<String>read(read.body(), "$[0].diagnosis"))
                    .isEqualTo("Capteur encrassé\nCâble usé");
            assertThat(JsonPath.<String>read(read.body(), "$[0].actions")).isNull();
            assertThat(JsonPath.<Integer>read(read.body(), "$[0].version")).isEqualTo(1);
            assertThat(JsonPath.<String>read(read.body(), "$[0].observedAt")).isEqualTo(OBSERVED);
            assertThat(Instant.parse(JsonPath.read(read.body(), "$[0].receivedAt")))
                    .isBetween(before, Instant.now());

            var updated =
                    report(
                            site,
                            id,
                            1,
                            "\"diagnosis\":\"Capteur encrassé\",\"actions\":\"Nettoyage, essai\"");
            assertThat(JsonPath.<Integer>read(updated.body(), "$.version")).isEqualTo(2);
            int revision = JsonPath.read(updated.body(), "$.revision");
            var next =
                    site.call(
                            "GET",
                            "sync/changes?includeWorkReports=true&cursor=" + cursor,
                            site.technicianToken(),
                            null);
            List<Map<String, Object>> changes = JsonPath.read(next.body(), "$.changes");
            assertThat(changes).hasSize(2);
            assertThat(changes.getFirst())
                    .containsEntry("operationId", first.toString())
                    .containsEntry("revision", firstRevision)
                    .containsEntry("version", 0)
                    .containsEntry("reportVersion", 1)
                    .containsEntry("diagnosis", "Capteur encrassé\nCâble usé")
                    .containsEntry("receivedAt", JsonPath.read(read.body(), "$[0].receivedAt"))
                    .doesNotContainKey("actions");
            assertThat(changes.getLast())
                    .containsEntry("revision", revision)
                    .containsEntry("workOrderId", id)
                    .containsEntry("version", 0)
                    .containsEntry("reportVersion", 2)
                    .containsEntry("diagnosis", "Capteur encrassé")
                    .containsEntry("actions", "Nettoyage, essai")
                    .containsEntry("observedAt", OBSERVED);
            assertThat(
                            JsonPath.<List<Map<String, Object>>>read(
                                    site.call(
                                                    "GET",
                                                    "sync/bootstrap?includeWorkReports=true",
                                                    site.technicianToken(),
                                                    null)
                                            .body(),
                                    "$.changes[?(@.type == 'WORK_REPORT')]"))
                    .containsExactly(changes.getLast());

            // A change decided on the former version is refused and leaves the report unchanged.
            var stored = site.jdbc().queryForMap(REPORT, UUID.fromString(id));
            var stale = report(site, id, 1, "\"diagnosis\":\"Autre\",\"actions\":null");
            assertProblem(stale, 409, "VERSION_CONFLICT");
            assertThat(JsonPath.<Integer>read(stale.body(), "$.currentVersion")).isEqualTo(2);
            assertThat(site.jdbc().queryForMap(REPORT, UUID.fromString(id))).isEqualTo(stored);

            var replay = report(site, site.technicianToken(), device, first, id, 0, body);
            assertThat(replay.statusCode()).isEqualTo(200);
            assertThat(replay.body()).isEqualTo(created.body());
            assertThat(site.jdbc().queryForMap(REPORT, UUID.fromString(id))).isEqualTo(stored);
            for (String reused :
                    List.of(
                            command(device, first, id, 0, "\"diagnosis\":\"Autre\""),
                            command(UUID.randomUUID(), first, id, 0, body),
                            "{\"deviceId\":\"%s\",\"operationId\":\"%s\",\"workOrderId\":\"%s\",\"baseVersion\":0,\"observedAt\":\"%s\",\"narrative\":\"Note\"}"
                                    .formatted(device, first, id, OBSERVED))) {
                assertProblem(
                        site.call("POST", "sync/operations", site.technicianToken(), reused),
                        409,
                        "OPERATION_ID_REUSED");
            }
            UUID note = UUID.randomUUID();
            assertThat(
                            site.call(
                                            "POST",
                                            "sync/operations",
                                            site.technicianToken(),
                                            "{\"deviceId\":\"%s\",\"operationId\":\"%s\",\"workOrderId\":\"%s\",\"baseVersion\":0,\"observedAt\":\"%s\",\"narrative\":\"Note\"}"
                                                    .formatted(device, note, id, OBSERVED))
                                    .statusCode())
                    .isEqualTo(200);
            assertProblem(
                    report(site, site.technicianToken(), device, note, id, 2, body),
                    409,
                    "OPERATION_ID_REUSED");
            assertThat(site.jdbc().queryForMap(REPORT, UUID.fromString(id))).isEqualTo(stored);

            // Waiting for a part keeps the report open; an interruption keeps it but closes it.
            assertThat(
                            transition(
                                            site,
                                            site.technicianToken(),
                                            id,
                                            "wait-for-part",
                                            "{\"version\":2}")
                                    .statusCode())
                    .isEqualTo(200);
            assertThat(report(site, id, 2, body).statusCode()).isEqualTo(200);
            assertThat(
                            transition(
                                            site,
                                            site.managerToken(),
                                            id,
                                            "interrupt",
                                            "{\"version\":3,\"reason\":\"Arrêt décidé\"}")
                                    .statusCode())
                    .isEqualTo(200);
            var closed = report(site, id, 3, body);
            assertProblem(closed, 409, "REPORT_NOT_ALLOWED");
            assertThat(JsonPath.<String>read(closed.body(), "$.currentStatus"))
                    .isEqualTo("CANCELLED");
            assertThat(report(site, site.technicianToken(), device, first, id, 0, body).body())
                    .isEqualTo(created.body());
            assertThat(
                            JsonPath.<Integer>read(
                                    reports(site, site.managerToken(), id).body(), "$[0].version"))
                    .isEqualTo(3);
            assertThat(site.note(site.technicianToken(), id).statusCode()).isEqualTo(200);
        });
    }

    @Test
    void INT06_NFRSEC01_reportIsWrittenAndReadOnlyWithinTheCallersScope() throws Exception {
        withSite(site -> {
            String body = "\"diagnosis\":\"Fuite\"";
            String planned = site.create();
            assertThat(site.plan(planned, site.technician(), JUNE, 0).statusCode()).isEqualTo(200);
            var notStarted = report(site, planned, 0, body);
            assertProblem(notStarted, 409, "REPORT_NOT_ALLOWED");
            assertThat(JsonPath.<String>read(notStarted.body(), "$.currentStatus"))
                    .isEqualTo("PLANNED");

            String id = started(site);
            UUID device = UUID.randomUUID();
            UUID operation = UUID.randomUUID();
            assertThat(
                            report(site, site.technicianToken(), device, operation, id, 0, body)
                                    .statusCode())
                    .isEqualTo(200);
            for (String other : List.of(site.create(), UUID.randomUUID().toString())) {
                assertProblem(report(site, other, 0, body), 404, "WORK_ORDER_NOT_FOUND");
            }
            assertProblem(
                    report(
                            site,
                            site.colleagueToken(),
                            UUID.randomUUID(),
                            UUID.randomUUID(),
                            id,
                            1,
                            body),
                    404,
                    "WORK_ORDER_NOT_FOUND");

            UUID elsewhere = site(site.jdbc(), "RAB");
            UUID outsider = account(site.jdbc(), "outsider@example.invalid", "MAINTENANCE_MANAGER");
            assign(site.jdbc(), outsider, elsewhere);
            String outsiderToken = login(site.http(), site.api(), "outsider@example.invalid");
            assertProblem(reports(site, outsiderToken, id), 404, "WORK_ORDER_NOT_FOUND");
            assertProblem(
                    reports(site, site.managerToken(), UUID.randomUUID().toString()),
                    404,
                    "WORK_ORDER_NOT_FOUND");
            assertProblem(reports(site, site.managerToken(), "not-an-id"), 400, "INVALID_REQUEST");
            assertProblem(reports(site, site.technicianToken(), id), 403, "ACCESS_DENIED");
            assertProblem(reports(site, null, id), 401, "SESSION_REJECTED");

            assertThat(reportChanges(site)).hasSize(1);
            assertThat(site.note(site.technicianToken(), id).statusCode()).isEqualTo(200);
            // Losing the role or the site closes the report, even to a replay.
            site.jdbc()
                    .update(
                            "DELETE FROM siyana.user_roles WHERE user_id = ? AND role = 'TECHNICIAN'",
                            site.technician());
            assertProblem(report(site, id, 1, body), 403, "ACCESS_DENIED");
            assertProblem(
                    report(site, site.technicianToken(), device, operation, id, 0, body),
                    403,
                    "ACCESS_DENIED");
            assertProblem(
                    site.call("GET", "sync/changes", site.technicianToken(), null),
                    403,
                    "ACCESS_DENIED");
            assertProblem(
                    site.call("GET", "sync/bootstrap", site.technicianToken(), null),
                    403,
                    "ACCESS_DENIED");
            site.jdbc()
                    .update(
                            "INSERT INTO siyana.user_roles (user_id, role) VALUES (?, 'TECHNICIAN')",
                            site.technician());
            unassign(site.jdbc(), site.technician(), site.siteId());
            assertThat(reportChanges(site)).isEmpty();
            var snapshot =
                    site.call(
                            "GET",
                            "sync/bootstrap?includeWorkReports=true",
                            site.technicianToken(),
                            null);
            assertThat(snapshot.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<List<Object>>read(snapshot.body(), "$.changes")).isEmpty();
            assertProblem(
                    report(site, site.technicianToken(), device, operation, id, 0, body),
                    404,
                    "WORK_ORDER_NOT_FOUND");
            assertThat(site.jdbc().queryForMap(REPORT, UUID.fromString(id)))
                    .containsEntry("version", 1L);
        });
    }

    @Test
    void INT06_SOC02_reportSaveSurvivesAConcurrentUpdateThatKeepsItsSite() throws Exception {
        withSite(site -> {
            String id = started(site);
            UUID added = site(site.jdbc(), "RAB");
            account(site.jdbc(), "admin@example.invalid", "ADMIN");
            String adminToken = login(site.http(), site.api(), "admin@example.invalid");
            String assignments = "{\"siteIds\":[\"%s\",\"%s\"]}".formatted(site.siteId(), added);

            try (var workers = Executors.newFixedThreadPool(2);
                    var gate = site.jdbc().getDataSource().getConnection()) {
                gate.setAutoCommit(false);
                // Pause the admin request when it tries to insert the new site assignment.
                int gatePid;
                try (var lock =
                        gate.prepareStatement(
                                "SELECT pg_backend_pid() FROM siyana.sites WHERE id = ? FOR UPDATE")) {
                    lock.setObject(1, added);
                    try (var locked = lock.executeQuery()) {
                        assertThat(locked.next()).isTrue();
                        gatePid = locked.getInt(1);
                    }
                }
                var update =
                        workers.submit(() ->
                                site.call(
                                        "PUT",
                                        "admin/accounts/" + site.technician() + "/sites",
                                        adminToken,
                                        assignments));
                List<Integer> adminPids =
                        await().atMost(30, TimeUnit.SECONDS)
                                .until(() -> blockedBy(site, gatePid), pids -> !pids.isEmpty());
                var saved = workers.submit(() -> report(site, id, 0, "\"diagnosis\":\"Fuite\""));
                // With the old delete-and-reinsert, the save waits on the old site row and loses
                // it.
                await().atMost(30, TimeUnit.SECONDS)
                        .until(() ->
                                saved.isDone() || !blockedBy(site, adminPids.getFirst()).isEmpty());
                gate.commit();

                assertThat(update.get(30, TimeUnit.SECONDS).statusCode()).isEqualTo(200);
                assertThat(saved.get(30, TimeUnit.SECONDS).statusCode()).isEqualTo(200);
                assertThat(reportChanges(site)).hasSize(1);
            }
        });
    }

    @Test
    void INT06_NFRSEC01_reportWaitsForConcurrentRemovalsAndInterruption() throws Exception {
        withSite(site -> {
            String id = started(site);
            var jdbc = site.jdbc();
            long watermark = jdbc.queryForObject(WATERMARK, Long.class);
            Request save = () -> report(site, id, 0, "\"diagnosis\":\"Fuite\"");

            assertProblem(
                    sendDuringSiteRemoval(jdbc, site.technician(), site.siteId(), save),
                    404,
                    "WORK_ORDER_NOT_FOUND");
            assign(jdbc, site.technician(), site.siteId());

            String restoreRole =
                    "INSERT INTO siyana.user_roles (user_id, role) VALUES (?, 'TECHNICIAN')";
            assertProblem(
                    sendDuringDelete(
                            jdbc,
                            "DELETE FROM siyana.user_roles WHERE user_id = ? AND role = 'TECHNICIAN'",
                            save,
                            site.technician()),
                    403,
                    "ACCESS_DENIED");
            jdbc.update(restoreRole, site.technician());
            assertProblem(
                    sendDuringRoleRemoval(site, id, site.technician(), "TECHNICIAN", save),
                    403,
                    "ACCESS_DENIED");
            jdbc.update(restoreRole, site.technician());

            assertProblem(
                    sendDuringDelete(
                            jdbc,
                            "UPDATE siyana.work_orders SET status = 'CANCELLED', version = version + 1 WHERE id = ?",
                            save,
                            UUID.fromString(id)),
                    409,
                    "REPORT_NOT_ALLOWED");
            assertThat(jdbc.queryForList(REPORT, UUID.fromString(id))).isEmpty();
            assertThat(jdbc.queryForObject(WATERMARK, Long.class)).isEqualTo(watermark);
        });
    }

    private static List<Integer> blockedBy(Site site, int pid) {
        return site.jdbc()
                .queryForList(
                        "SELECT pid FROM pg_stat_activity WHERE ? = ANY(pg_blocking_pids(pid))",
                        Integer.class,
                        pid);
    }

    @Test
    void INT06_SYN03_legacyJournalSkipsReportsAndKeepsTheNoteContract() throws Exception {
        withSite(site -> {
            String id = started(site);
            String token = site.technicianToken();
            var bootstrap = site.call("GET", "sync/bootstrap", token, null);
            assertThat(bootstrap.statusCode()).isEqualTo(200);
            int cursor = JsonPath.read(bootstrap.body(), "$.nextCursor");

            var report = report(site, id, 0, "\"diagnosis\":\"Fuite\"");
            assertThat(report.statusCode()).isEqualTo(200);
            int reportRevision = JsonPath.read(report.body(), "$.revision");
            String journal = "sync/changes?cursor=" + cursor;
            for (String path :
                    List.of(
                            journal + "&includeWorkReports=",
                            "sync/bootstrap?includeWorkReports=")) {
                var invalid = site.call("GET", path, token, null);
                assertProblem(invalid, 400, "INVALID_REQUEST");
                assertThat(invalid.body()).doesNotContain("nextCursor");
            }
            var legacy = site.call("GET", journal, token, null);
            assertThat(legacy.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<List<Object>>read(legacy.body(), "$.changes")).isEmpty();
            assertThat(JsonPath.<Boolean>read(legacy.body(), "$.hasMore")).isFalse();
            assertThat(JsonPath.<Integer>read(legacy.body(), "$.nextCursor"))
                    .isEqualTo(reportRevision);

            var note = site.note(token, id);
            assertThat(note.statusCode()).isEqualTo(200);
            int noteRevision = JsonPath.read(note.body(), "$.revision");
            var mixed = site.call("GET", journal, token, null);
            List<Map<String, Object>> notes = JsonPath.read(mixed.body(), "$.changes");
            assertThat(notes).hasSize(1);
            assertThat(notes.getFirst())
                    .containsEntry("revision", noteRevision)
                    .containsEntry("narrative", "Visite fictive")
                    .doesNotContainKeys("type", "reportVersion");
            assertThat(site.call("GET", journal + "&includeWorkReports=false", token, null).body())
                    .isEqualTo(mixed.body());

            var optedIn = site.call("GET", journal + "&includeWorkReports=true", token, null);
            assertThat(JsonPath.<List<Integer>>read(optedIn.body(), "$.changes[*].revision"))
                    .containsExactly(reportRevision, noteRevision);
            assertThat(JsonPath.<List<String>>read(optedIn.body(), "$.changes[*].type"))
                    .containsExactly("WORK_REPORT");
            assertProblem(
                    site.call("GET", journal + "&includeWorkReports=invalid", token, null),
                    400,
                    "INVALID_REQUEST");
        });
    }

    @Test
    void INT06_NFRSEC01_reportReadRechecksManagerRoleWithSiteAccess() throws Exception {
        withSite(site -> {
            String id = started(site);
            assertThat(report(site, id, 0, "\"diagnosis\":\"Fuite\"").statusCode()).isEqualTo(200);
            UUID order = UUID.fromString(id);
            assertThat(site.orders().reports(site.manager(), order)).hasSize(1);

            // The controller may already have checked this role before it was revoked.
            site.jdbc()
                    .update(
                            "DELETE FROM siyana.user_roles WHERE user_id = ? AND role = 'MAINTENANCE_MANAGER'",
                            site.manager());
            assertThatThrownBy(() -> site.orders().reports(site.manager(), order))
                    .isInstanceOf(Accounts.Forbidden.class);
        });
    }

    @Test
    void INT06_SYN03_receiptFailureRollsBackReportAndJournalBeforeRetry() throws Exception {
        withSite(site -> {
            String id = started(site);
            assertThat(report(site, id, 0, "\"diagnosis\":\"Fuite\"").statusCode()).isEqualTo(200);
            var stored = site.jdbc().queryForMap(REPORT, UUID.fromString(id));
            long watermark = site.jdbc().queryForObject(WATERMARK, Long.class);
            var journal = reportChanges(site);
            UUID device = UUID.randomUUID();
            UUID operation = UUID.randomUUID();
            String body = "\"actions\":\"Réparation\"";

            site.jdbc()
                    .execute(
                            """
                            ALTER TABLE siyana.work_report_operations ADD CONSTRAINT reject_test_receipt
                            CHECK (operation_id <> '%s')
                            """
                                    .formatted(operation));
            var failed = report(site, site.technicianToken(), device, operation, id, 1, body);
            assertThat(failed.statusCode()).isEqualTo(500);
            assertThat(site.jdbc().queryForMap(REPORT, UUID.fromString(id))).isEqualTo(stored);
            assertThat(site.jdbc().queryForObject(WATERMARK, Long.class)).isEqualTo(watermark);
            assertThat(reportChanges(site)).isEqualTo(journal);

            site.jdbc()
                    .execute(
                            "ALTER TABLE siyana.work_report_operations DROP CONSTRAINT reject_test_receipt");
            var retried = report(site, site.technicianToken(), device, operation, id, 1, body);
            assertThat(retried.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<Number>read(retried.body(), "$.revision").longValue())
                    .isEqualTo(watermark + 1);
            assertThat(JsonPath.<Integer>read(retried.body(), "$.version")).isEqualTo(2);
            assertThat(reportChanges(site)).hasSize(2);
        });
    }

    @Test
    void INT06_reportTimestampsMustRoundTripThroughPostgres() throws Exception {
        withSite(site -> {
            String id = started(site);
            String token = site.technicianToken();
            UUID operation = UUID.randomUUID();
            String command =
                    command(UUID.randomUUID(), operation, id, 0, "\"diagnosis\":\"Fuite\"");
            long watermark = site.jdbc().queryForObject(WATERMARK, Long.class);

            assertProblem(
                    site.call(
                            "POST",
                            "sync/operations",
                            token,
                            command.replace(OBSERVED, "0000-02-29T12:00:00Z")),
                    400,
                    "INVALID_OPERATION");
            assertThat(site.jdbc().queryForObject(WATERMARK, Long.class)).isEqualTo(watermark);
            assertThat(site.jdbc().queryForList(REPORT, UUID.fromString(id))).isEmpty();
            assertThat(reportChanges(site)).isEmpty();

            String supported = "0001-01-01T00:00:00.000001Z";
            String corrected = command.replace(OBSERVED, supported);
            var accepted = site.call("POST", "sync/operations", token, corrected);
            assertThat(accepted.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<Number>read(accepted.body(), "$.revision").longValue())
                    .isEqualTo(watermark + 1);
            var replayed = site.call("POST", "sync/operations", token, corrected);
            assertThat(replayed.statusCode()).isEqualTo(200);
            assertThat(replayed.body()).isEqualTo(accepted.body());

            var manager = reports(site, site.managerToken(), id);
            assertThat(manager.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<String>read(manager.body(), "$[0].observedAt"))
                    .isEqualTo(supported);
            for (String route : List.of("sync/bootstrap", "sync/changes")) {
                var loaded = site.call("GET", route + "?includeWorkReports=true", token, null);
                assertThat(loaded.statusCode()).isEqualTo(200);
                assertThat(JsonPath.<List<String>>read(loaded.body(), "$.changes[*].observedAt"))
                        .containsExactly(supported);
            }
        });
    }

    @Test
    void INT06_invalidReportCommandsAreRefusedWithoutChange() throws Exception {
        withSite(site -> {
            String id = started(site);
            String tooLong = "a".repeat(4001);
            for (String body :
                    List.of(
                            "\"diagnosis\":null,\"actions\":null",
                            "\"diagnosis\":\"  \"",
                            "\"actions\":\"\"",
                            "\"diagnosis\":\"" + tooLong + "\"",
                            "\"diagnosis\":\"a\\u0000b\"",
                            "\"diagnosis\":\"\\ud800\"")) {
                assertProblem(report(site, id, 0, body), 400, "INVALID_OPERATION");
            }
            String valid = "\"diagnosis\":\"Fuite\"";
            UUID device = UUID.randomUUID();
            for (String json :
                    List.of(
                            command(device, UUID.randomUUID(), id, 0, valid)
                                    .replace(",\"observedAt\":\"" + OBSERVED + "\"", ""),
                            command(device, UUID.randomUUID(), id, 0, valid)
                                    .replace(OBSERVED, "2027-06-01T08:15:00+01:00"),
                            command(device, UUID.randomUUID(), id, -1, valid))) {
                assertProblem(
                        site.call("POST", "sync/operations", site.technicianToken(), json),
                        400,
                        "INVALID_OPERATION");
            }
            for (String json :
                    List.of(
                            command(device, UUID.randomUUID(), id, 0, "\"diagnosis\":12"),
                            command(device, UUID.randomUUID(), id, 0, valid)
                                    .replace("WORK_REPORT", "WORK_PLAN"),
                            command(device, UUID.randomUUID(), id, 0, valid)
                                    .replace("\"WORK_REPORT\"", "7"))) {
                assertProblem(
                        site.call("POST", "sync/operations", site.technicianToken(), json),
                        400,
                        "INVALID_REQUEST");
            }
            assertThat(
                            site.jdbc()
                                    .queryForObject(
                                            "SELECT count(*) FROM siyana.work_reports",
                                            Integer.class))
                    .isZero();
            assertThat(report(site, id, 0, "\"actions\":\"" + "é".repeat(4000) + "\"").statusCode())
                    .isEqualTo(200);
        });
    }

    @Test
    void INT06_SYN02_concurrentRetriesOfOneCommandApplyItOnce() throws Exception {
        withSite(site -> {
            String id = started(site);
            String command =
                    command(
                            UUID.randomUUID(),
                            UUID.randomUUID(),
                            id,
                            0,
                            "\"diagnosis\":\"Roulement\"");
            long watermark = site.jdbc().queryForObject(WATERMARK, Long.class);
            Callable<HttpResponse<String>> send =
                    () -> site.call("POST", "sync/operations", site.technicianToken(), command);
            var bodies = new ArrayList<String>();
            try (var pool = Executors.newFixedThreadPool(4)) {
                for (Future<HttpResponse<String>> response :
                        pool.invokeAll(List.of(send, send, send, send))) {
                    assertThat(response.get().statusCode()).isEqualTo(200);
                    bodies.add(response.get().body());
                }
            }
            assertThat(bodies).hasSize(4).containsOnly(bodies.getFirst());
            assertThat(site.jdbc().queryForObject(WATERMARK, Long.class)).isEqualTo(watermark + 1);
            assertThat(site.jdbc().queryForMap(REPORT, UUID.fromString(id)))
                    .containsEntry("version", 1L);
            assertThat(
                            site.jdbc()
                                    .queryForObject(
                                            "SELECT count(*) FROM siyana.work_report_operations",
                                            Integer.class))
                    .isOne();
        });
    }

    @Test
    void INT06_concurrentChangesOnTheSameVersionKeepOnlyOne() throws Exception {
        withSite(site -> {
            String id = started(site);
            var commands = new ArrayList<Callable<HttpResponse<String>>>();
            for (String diagnosis : List.of("Roulement", "Courroie", "Capteur", "Câble")) {
                commands.add(() -> report(site, id, 0, "\"diagnosis\":\"" + diagnosis + "\""));
            }
            var statuses = new ArrayList<Integer>();
            try (var pool = Executors.newFixedThreadPool(commands.size())) {
                for (Future<HttpResponse<String>> response : pool.invokeAll(commands)) {
                    statuses.add(response.get().statusCode());
                    if (response.get().statusCode() == 409) {
                        assertProblem(response.get(), 409, "VERSION_CONFLICT");
                    }
                }
            }
            assertThat(statuses).containsExactlyInAnyOrder(200, 409, 409, 409);
            assertThat(site.jdbc().queryForMap(REPORT, UUID.fromString(id)))
                    .containsEntry("version", 1L);
            assertThat(
                            site.jdbc()
                                    .queryForObject(
                                            "SELECT count(*) FROM siyana.work_report_operations",
                                            Integer.class))
                    .isOne();
        });
    }
}
