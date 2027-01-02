package ma.siyana.workorders;

import static ma.siyana.assets.SiteIntegrationTest.account;
import static ma.siyana.assets.SiteIntegrationTest.assertProblem;
import static ma.siyana.assets.SiteIntegrationTest.assign;
import static ma.siyana.assets.SiteIntegrationTest.login;
import static ma.siyana.assets.SiteIntegrationTest.sendDuringSiteRemoval;
import static ma.siyana.assets.SiteIntegrationTest.site;
import static ma.siyana.assets.SiteIntegrationTest.unassign;
import static ma.siyana.workorders.WorkOrderPlanningIntegrationTest.JUNE;
import static ma.siyana.workorders.WorkOrderPlanningIntegrationTest.withSite;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.jayway.jsonpath.JsonPath;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import ma.siyana.assets.SiteIntegrationTest.Request;
import ma.siyana.workorders.WorkOrderPlanningIntegrationTest.Site;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class WorkOrderTransitionIntegrationTest {
    private static final List<String> COMMANDS =
            List.of("assignment", "start", "wait-for-part", "resume", "cancel", "interrupt");

    private static HttpResponse<String> act(
            Site site, String token, String id, String command, String body) throws Exception {
        return site.call("POST", "work-orders/" + id + "/" + command, token, body);
    }

    /** Sends the command with its role, the current version and a reason when one is needed. */
    private static HttpResponse<String> act(Site site, String id, String command) throws Exception {
        long version = (Long) site.state(id).get("version");
        if (command.equals("assignment")) {
            return site.plan(id, site.technician(), JUNE, version);
        }
        boolean manager = command.equals("cancel") || command.equals("interrupt");
        return act(
                site,
                manager ? site.managerToken() : site.technicianToken(),
                id,
                command,
                manager
                        ? "{\"version\":%d,\"reason\":\"Arrêt décidé\"}".formatted(version)
                        : "{\"version\":%d}".formatted(version));
    }

    @Test
    void INT05_allowedTransitionsKeepTheirAuthorReasonAndServerDate() throws Exception {
        withSite(site -> {
            Instant before = Instant.now().truncatedTo(ChronoUnit.MICROS);
            String interrupted = site.create();
            for (String command :
                    List.of(
                            "assignment",
                            "start",
                            "wait-for-part",
                            "resume",
                            "wait-for-part",
                            "interrupt")) {
                if (command.equals("interrupt")) {
                    // Work recorded before the interruption is kept (ADR-002).
                    assertThat(site.note(site.technicianToken(), interrupted).statusCode())
                            .isEqualTo(200);
                }
                var moved = act(site, interrupted, command);
                assertThat(moved.statusCode()).isEqualTo(200);
                assertThat(
                                site.call(
                                                "GET",
                                                "work-orders/" + interrupted,
                                                site.managerToken(),
                                                null)
                                        .body())
                        .isEqualTo(moved.body());
            }
            assertThat(site.note(site.technicianToken(), interrupted).statusCode()).isEqualTo(200);
            assertThat(site.state(interrupted).get("status")).isEqualTo("CANCELLED");
            assertThat(site.state(interrupted).get("assignee_id")).isEqualTo(site.technician());
            assertThat(site.state(interrupted).get("version")).isEqualTo(6L);
            var events = site.events(interrupted);
            assertThat(events)
                    .extracting(event -> event.get("action"))
                    .containsExactly(
                            "WORK_ORDER_PLANNED",
                            "WORK_ORDER_STARTED",
                            "WORK_ORDER_WAITING_PART",
                            "WORK_ORDER_RESUMED",
                            "WORK_ORDER_WAITING_PART",
                            "WORK_ORDER_INTERRUPTED");
            assertThat(events)
                    .extracting(event -> event.get("actor_id"))
                    .containsExactly(
                            site.manager(),
                            site.technician(),
                            site.technician(),
                            site.technician(),
                            site.technician(),
                            site.manager());
            assertThat(events)
                    .allSatisfy(event ->
                            assertThat(((Timestamp) event.get("occurred_at")).toInstant())
                                    .isBetween(before, Instant.now()));
            String details = (String) events.getLast().get("details");
            assertThat(JsonPath.<String>read(details, "$.reason")).isEqualTo("Arrêt décidé");
            assertThat(JsonPath.<String>read(details, "$.status")).isEqualTo("CANCELLED");
            // The cancelled OT leaves the technician's list; its work and notes are kept.
            assertThat(site.assigned(site.technicianToken())).isEmpty();
            assertThat(
                            (List<?>)
                                    JsonPath.read(
                                            site.call(
                                                            "GET",
                                                            "equipment",
                                                            site.technicianToken(),
                                                            null)
                                                    .body(),
                                            "$"))
                    .isEmpty();
            assertThat(
                            JsonPath.<List<String>>read(
                                    site.call("GET", "sync/changes", site.technicianToken(), null)
                                            .body(),
                                    "$.changes[*].workOrderId"))
                    .containsExactly(interrupted, interrupted);

            String started = site.create();
            for (String command : List.of("assignment", "start", "interrupt")) {
                assertThat(act(site, started, command).statusCode()).isEqualTo(200);
            }
            assertThat(site.state(started).get("status")).isEqualTo("CANCELLED");
            assertThat(site.events(started).getLast().get("action"))
                    .isEqualTo("WORK_ORDER_INTERRUPTED");

            String unplanned = site.create();
            String planned = site.create();
            assertThat(act(site, planned, "assignment").statusCode()).isEqualTo(200);
            assertThat(site.assigned(site.technicianToken())).containsExactly(planned);
            for (String id : List.of(unplanned, planned)) {
                var cancelled = act(site, id, "cancel");
                assertThat(cancelled.statusCode()).isEqualTo(200);
                assertThat(JsonPath.<String>read(cancelled.body(), "$.status"))
                        .isEqualTo("CANCELLED");
                assertThat(site.events(id).getLast().get("action"))
                        .isEqualTo("WORK_ORDER_CANCELLED");
            }
            assertThat(site.state(unplanned).get("assignee_id")).isNull();
            assertThat(site.assigned(site.technicianToken())).isEmpty();
        });
    }

    @Test
    void INT05_forbiddenTransitionsAreRefusedWithoutChange() throws Exception {
        withSite(site -> {
            var paths =
                    Map.of(
                            "NEW", List.<String>of(),
                            "PLANNED", List.of("assignment"),
                            "IN_PROGRESS", List.of("assignment", "start"),
                            "WAITING_PART", List.of("assignment", "start", "wait-for-part"),
                            "CANCELLED", List.of("assignment", "cancel"));
            var allowed =
                    Map.of(
                            "NEW", List.of("assignment", "cancel"),
                            "PLANNED", List.of("assignment", "start", "cancel"),
                            "IN_PROGRESS", List.of("wait-for-part", "interrupt"),
                            "WAITING_PART", List.of("resume", "interrupt"),
                            "CANCELLED", List.<String>of());
            int refusals = 0;
            for (var path : paths.entrySet()) {
                String id = site.create();
                for (String step : path.getValue()) {
                    assertThat(act(site, id, step).statusCode()).isEqualTo(200);
                }
                var before = site.state(id);
                int events = site.events(id).size();
                assertThat(before.get("status")).isEqualTo(path.getKey());
                for (String command : COMMANDS) {
                    if (allowed.get(path.getKey()).contains(command)) {
                        continue;
                    }
                    var refused = act(site, id, command);
                    boolean technicianCommand =
                            List.of("start", "wait-for-part", "resume").contains(command);
                    if (technicianCommand && before.get("assignee_id") == null) {
                        // Nobody is assigned yet, so the OT is not the technician's.
                        assertProblem(refused, 404, "WORK_ORDER_NOT_FOUND");
                    } else {
                        assertProblem(refused, 409, "TRANSITION_NOT_ALLOWED");
                        assertThat(JsonPath.<String>read(refused.body(), "$.currentStatus"))
                                .isEqualTo(path.getKey());
                    }
                    assertThat(site.state(id)).isEqualTo(before);
                    assertThat(site.events(id)).hasSize(events);
                    refusals++;
                }
                // Finishing, returning and closing are not delivered yet (INT-06, INT-07).
                for (String unsupported : List.of("finish", "close", "return", "START", "plan")) {
                    assertProblem(
                            act(site, site.managerToken(), id, unsupported, "{\"version\":0}"),
                            400,
                            "INVALID_REQUEST");
                }
            }
            assertThat(refusals).isEqualTo(21);

            // Cancellation and interruption need a reason; the other commands take none.
            String id = site.create();
            for (String invalid :
                    List.of(
                            "",
                            "{",
                            "{\"version\":0}",
                            "{\"reason\":\"Doublon\"}",
                            "{\"version\":0,\"reason\":\"  \"}",
                            "{\"version\":0,\"reason\":null}",
                            "{\"version\":0,\"reason\":\"" + "x".repeat(1001) + "\"}",
                            "{\"version\":0,\"reason\":\"a\\u0000\"}",
                            "{\"version\":0,\"reason\":\"a\\ud800\"}",
                            "{\"version\":-1,\"reason\":\"Doublon\"}",
                            "{\"version\":0,\"reason\":\"Doublon\",\"status\":\"CANCELLED\"}")) {
                assertProblem(
                        act(site, site.managerToken(), id, "cancel", invalid),
                        400,
                        "INVALID_REQUEST");
            }
            assertProblem(
                    act(
                            site,
                            site.managerToken(),
                            "not-a-uuid",
                            "cancel",
                            "{\"version\":0,\"reason\":\"x\"}"),
                    400,
                    "INVALID_REQUEST");
            assertThat(act(site, id, "assignment").statusCode()).isEqualTo(200);
            assertProblem(
                    act(
                            site,
                            site.technicianToken(),
                            id,
                            "start",
                            "{\"version\":1,\"reason\":\"x\"}"),
                    400,
                    "INVALID_REQUEST");
            var stale = act(site, site.technicianToken(), id, "start", "{\"version\":0}");
            assertProblem(stale, 409, "VERSION_CONFLICT");
            assertThat(JsonPath.<Integer>read(stale.body(), "$.currentVersion")).isEqualTo(1);
            assertThat(site.state(id).get("status")).isEqualTo("PLANNED");
            assertThat(site.events(id)).hasSize(1);
        });
    }

    @Test
    void NFRSEC01_transitionsStayWithinRoleSiteAndAssignment() throws Exception {
        withSite(site -> {
            var jdbc = site.jdbc();
            UUID rabat = site(jdbc, "RAB");
            assign(
                    jdbc,
                    account(jdbc, "rabat.manager@example.invalid", "MAINTENANCE_MANAGER"),
                    rabat);
            assign(jdbc, account(jdbc, "rabat.technician@example.invalid", "TECHNICIAN"), rabat);
            account(jdbc, "admin@example.invalid", "ADMIN");
            String rabatManager = login(site.http(), site.api(), "rabat.manager@example.invalid");
            String rabatTechnician =
                    login(site.http(), site.api(), "rabat.technician@example.invalid");
            String adminToken = login(site.http(), site.api(), "admin@example.invalid");
            String id = site.create();
            assertThat(act(site, id, "assignment").statusCode()).isEqualTo(200);
            String start = "{\"version\":1}";
            String cancel = "{\"version\":1,\"reason\":\"Doublon\"}";
            String unknownId = UUID.randomUUID().toString();

            // Another technician of the site, another site and an unknown id get the same answer.
            var unknown = act(site, site.colleagueToken(), unknownId, "start", start);
            assertProblem(unknown, 404, "WORK_ORDER_NOT_FOUND");
            for (String token : List.of(site.colleagueToken(), rabatTechnician)) {
                assertThat(act(site, token, id, "start", start).body().replace(id, unknownId))
                        .isEqualTo(unknown.body());
            }
            var foreign = act(site, rabatManager, unknownId, "cancel", cancel).body();
            assertThat(act(site, rabatManager, id, "cancel", cancel).body().replace(id, unknownId))
                    .isEqualTo(foreign);
            // The command fixes the role, checked before the body is read.
            for (String token : List.of(site.technicianToken(), adminToken)) {
                assertProblem(act(site, token, id, "cancel", "{"), 403, "ACCESS_DENIED");
                assertProblem(act(site, token, id, "interrupt", "{"), 403, "ACCESS_DENIED");
            }
            for (String token : List.of(site.managerToken(), adminToken)) {
                assertProblem(act(site, token, id, "start", "{"), 403, "ACCESS_DENIED");
            }
            assertProblem(act(site, null, id, "start", start), 401, "SESSION_REJECTED");
            assertThat(site.state(id).get("version")).isEqualTo(1L);

            // Site assignments are read on every request, and a concurrent removal is waited for.
            unassign(jdbc, site.technician(), site.siteId());
            assertProblem(
                    act(site, site.technicianToken(), id, "start", start),
                    404,
                    "WORK_ORDER_NOT_FOUND");
            assign(jdbc, site.technician(), site.siteId());
            assertProblem(
                    sendDuringSiteRemoval(
                            jdbc,
                            site.technician(),
                            site.siteId(),
                            () -> act(site, site.technicianToken(), id, "start", start)),
                    404,
                    "WORK_ORDER_NOT_FOUND");
            assertProblem(
                    sendDuringSiteRemoval(
                            jdbc,
                            site.manager(),
                            site.siteId(),
                            () -> act(site, site.managerToken(), id, "cancel", cancel)),
                    404,
                    "WORK_ORDER_NOT_FOUND");
            assertThat(site.state(id).get("status")).isEqualTo("PLANNED");
            assertThat(site.events(id)).hasSize(1);
            assign(jdbc, site.technician(), site.siteId());
            assertThat(act(site, site.technicianToken(), id, "start", start).statusCode())
                    .isEqualTo(200);
        });
    }

    @Test
    void NFRSEC01_roleRemovalWhileCommandWaitsPreventsMutation() throws Exception {
        withSite(site -> {
            String id = site.create();
            assertThat(act(site, id, "assignment").statusCode()).isEqualTo(200);
            var before = site.state(id);
            var events = site.events(id);

            assertProblem(
                    sendDuringRoleRemoval(
                            site,
                            id,
                            site.technician(),
                            "TECHNICIAN",
                            () ->
                                    act(
                                            site,
                                            site.technicianToken(),
                                            id,
                                            "start",
                                            "{\"version\":1}")),
                    403,
                    "ACCESS_DENIED");
            assertThat(site.state(id)).isEqualTo(before);
            assertThat(site.events(id)).isEqualTo(events);

            assertProblem(
                    sendDuringRoleRemoval(
                            site,
                            id,
                            site.manager(),
                            "MAINTENANCE_MANAGER",
                            () ->
                                    act(
                                            site,
                                            site.managerToken(),
                                            id,
                                            "cancel",
                                            "{\"version\":1,\"reason\":\"Doublon\"}")),
                    403,
                    "ACCESS_DENIED");
            assertThat(site.state(id)).isEqualTo(before);
            assertThat(site.events(id)).isEqualTo(events);
            site.jdbc()
                    .update(
                            "INSERT INTO siyana.user_roles (user_id, role) VALUES (?, ?)",
                            site.manager(),
                            "MAINTENANCE_MANAGER");
            site.jdbc()
                    .update(
                            "INSERT INTO siyana.user_roles (user_id, role) VALUES (?, ?)",
                            site.technician(),
                            "TECHNICIAN");

            assertProblem(
                    sendDuringRoleRemoval(
                            site,
                            id,
                            site.manager(),
                            "MAINTENANCE_MANAGER",
                            () -> site.plan(id, site.technician(), JUNE, 1L)),
                    403,
                    "ACCESS_DENIED");
            assertThat(site.state(id)).isEqualTo(before);
            assertThat(site.events(id)).isEqualTo(events);
        });
    }

    static HttpResponse<String> sendDuringRoleRemoval(
            Site site, String id, UUID account, String role, Request request) throws Exception {
        try (var pool = Executors.newSingleThreadExecutor();
                var connection = site.jdbc().getDataSource().getConnection()) {
            connection.setAutoCommit(false);
            int blocker;
            try (var pid = connection.createStatement();
                    var result = pid.executeQuery("SELECT pg_backend_pid()")) {
                result.next();
                blocker = result.getInt(1);
            }
            try (var lock =
                    connection.prepareStatement(
                            "SELECT 1 FROM siyana.work_orders WHERE id = ? FOR UPDATE")) {
                lock.setObject(1, UUID.fromString(id));
                lock.executeQuery().close();
            }
            var response =
                    CompletableFuture.supplyAsync(
                            () -> {
                                try {
                                    return request.send();
                                } catch (Exception failure) {
                                    throw new CompletionException(failure);
                                }
                            },
                            pool);
            await().atMost(Duration.ofSeconds(30))
                    .until(() ->
                            site.jdbc()
                                            .queryForObject(
                                                    """
                                                    SELECT count(*) FROM pg_stat_activity
                                                    WHERE ? = ANY(pg_blocking_pids(pid))
                                                    """,
                                                    Integer.class,
                                                    blocker)
                                    == 1);
            // The waiting command must not hold the role: the removal fails instead of hanging.
            var removal = new JdbcTemplate(site.jdbc().getDataSource());
            removal.setQueryTimeout(10);
            assertThat(
                            removal.update(
                                    "DELETE FROM siyana.user_roles WHERE user_id = ? AND role = ?",
                                    account,
                                    role))
                    .isEqualTo(1);
            connection.rollback();
            return response.get(30, TimeUnit.SECONDS);
        }
    }

    @Test
    void INT05_concurrentCommandsOnOneVersionLetExactlyOneWin() throws Exception {
        withSite(site -> {
            String id = site.create();
            assertThat(act(site, id, "assignment").statusCode()).isEqualTo(200);
            List<HttpResponse<String>> responses = new ArrayList<>();
            // A held row lock makes both commands wait, then race on version 1.
            try (var pool = Executors.newFixedThreadPool(2);
                    var connection = site.jdbc().getDataSource().getConnection()) {
                connection.setAutoCommit(false);
                try (var lock =
                        connection.prepareStatement(
                                "SELECT 1 FROM siyana.work_orders WHERE id = ? FOR UPDATE")) {
                    lock.setObject(1, UUID.fromString(id));
                    lock.executeQuery().close();
                }
                var commands =
                        List.of(
                                        new String[] {
                                            site.technicianToken(), "start", "{\"version\":1}"
                                        },
                                        new String[] {
                                            site.managerToken(),
                                            "cancel",
                                            "{\"version\":1,\"reason\":\"Doublon\"}"
                                        })
                                .stream()
                                .map(command ->
                                        CompletableFuture.supplyAsync(
                                                () -> {
                                                    try {
                                                        return act(
                                                                site,
                                                                command[0],
                                                                id,
                                                                command[1],
                                                                command[2]);
                                                    } catch (Exception failure) {
                                                        throw new CompletionException(failure);
                                                    }
                                                },
                                                pool))
                                .toList();
                await().atMost(Duration.ofSeconds(30))
                        .until(() ->
                                site.jdbc()
                                                .queryForObject(
                                                        """
                                                        SELECT count(*) FROM pg_stat_activity
                                                        WHERE datname = current_database() AND wait_event_type = 'Lock'
                                                        """,
                                                        Integer.class)
                                        >= 2);
                connection.rollback();
                for (var command : commands) {
                    responses.add(command.get(30, TimeUnit.SECONDS));
                }
            }
            assertThat(responses)
                    .extracting(HttpResponse::statusCode)
                    .containsExactlyInAnyOrder(200, 409);
            var loser =
                    responses.stream().filter(r -> r.statusCode() == 409).findFirst().orElseThrow();
            assertProblem(loser, 409, "VERSION_CONFLICT");
            assertThat(JsonPath.<Integer>read(loser.body(), "$.currentVersion")).isEqualTo(2);
            assertThat(site.state(id).get("version")).isEqualTo(2L);
            assertThat(site.events(id)).hasSize(2);
        });
    }
}
