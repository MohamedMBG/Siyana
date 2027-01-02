package ma.siyana.workorders;

import static ma.siyana.assets.SiteIntegrationTest.account;
import static ma.siyana.assets.SiteIntegrationTest.assertProblem;
import static ma.siyana.assets.SiteIntegrationTest.assign;
import static ma.siyana.assets.SiteIntegrationTest.equipment;
import static ma.siyana.assets.SiteIntegrationTest.line;
import static ma.siyana.assets.SiteIntegrationTest.login;
import static ma.siyana.assets.SiteIntegrationTest.runWithContext;
import static ma.siyana.assets.SiteIntegrationTest.send;
import static ma.siyana.assets.SiteIntegrationTest.sendDuringSiteRemoval;
import static ma.siyana.assets.SiteIntegrationTest.site;
import static ma.siyana.assets.SiteIntegrationTest.unassign;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.jayway.jsonpath.JsonPath;
import java.net.http.HttpClient;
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
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class WorkOrderPlanningIntegrationTest {
    private static final String STATE =
            "SELECT status, assignee_id, planned_at, version FROM siyana.work_orders WHERE id = ?";
    private static final String EVENTS =
            """
            SELECT actor_id, action, CAST(details AS text) AS details, occurred_at
            FROM siyana.audit_events WHERE resource_type = 'WORK_ORDER' AND resource_id = ?
            ORDER BY id
            """;
    static final String JUNE = "2027-06-01T07:00:00Z";
    private static final String JULY = "2027-07-01T07:00:00.5Z";

    /** One site with its machine, a manager and two technicians, all logged in. */
    record Site(
            WorkOrders orders,
            JdbcTemplate jdbc,
            HttpClient http,
            String api,
            UUID siteId,
            UUID machine,
            UUID manager,
            UUID technician,
            UUID colleague,
            String managerToken,
            String technicianToken,
            String colleagueToken) {
        HttpResponse<String> call(String method, String path, String token, String body)
                throws Exception {
            return send(http, method, api + path, token, body);
        }

        String create() throws Exception {
            var created =
                    call(
                            "POST",
                            "work-orders",
                            managerToken,
                            "{\"equipmentId\":\"%s\",\"kind\":\"CORRECTIVE\",\"priority\":\"HIGH\",\"dueAt\":\"2027-06-30T00:00:00Z\"}"
                                    .formatted(machine));
            assertThat(created.statusCode()).isEqualTo(201);
            return JsonPath.read(created.body(), "$.id");
        }

        HttpResponse<String> plan(String token, String id, UUID assignee, String date, long version)
                throws Exception {
            return call(
                    "PUT",
                    "work-orders/" + id + "/assignment",
                    token,
                    "{\"technicianId\":\"%s\",\"plannedAt\":\"%s\",\"version\":%d}"
                            .formatted(assignee, date, version));
        }

        HttpResponse<String> plan(String id, UUID assignee, String date, long version)
                throws Exception {
            return plan(managerToken, id, assignee, date, version);
        }

        HttpResponse<String> note(String token, String id) throws Exception {
            return call(
                    "POST",
                    "sync/operations",
                    token,
                    "{\"deviceId\":\"%s\",\"operationId\":\"%s\",\"workOrderId\":\"%s\",\"baseVersion\":0,\"observedAt\":\"2027-06-01T08:00:00Z\",\"narrative\":\"Visite fictive\"}"
                            .formatted(UUID.randomUUID(), UUID.randomUUID(), id));
        }

        List<String> assigned(String token) throws Exception {
            return JsonPath.read(
                    call("GET", "sync/bootstrap", token, null).body(), "$.workOrders[*].id");
        }

        Map<String, Object> state(String id) {
            return jdbc.queryForMap(STATE, UUID.fromString(id));
        }

        List<Map<String, Object>> events(String id) {
            return jdbc.queryForList(EVENTS, UUID.fromString(id));
        }
    }

    interface SiteScenario {
        void run(Site site) throws Exception;
    }

    static void withSite(SiteScenario scenario) throws Exception {
        runWithContext((context, jdbc, http, api) -> {
            UUID casablanca = site(jdbc, "CAS");
            UUID machine = equipment(jdbc, casablanca, line(jdbc, casablanca, "CAS-L1"));
            UUID manager = account(jdbc, "manager@example.invalid", "MAINTENANCE_MANAGER");
            UUID technician = account(jdbc, "technician@example.invalid", "TECHNICIAN");
            UUID colleague = account(jdbc, "colleague@example.invalid", "TECHNICIAN");
            for (UUID member : List.of(manager, technician, colleague)) {
                assign(jdbc, member, casablanca);
            }
            scenario.run(
                    new Site(
                            context.getBean(WorkOrders.class),
                            jdbc,
                            http,
                            api,
                            casablanca,
                            machine,
                            manager,
                            technician,
                            colleague,
                            login(http, api, "manager@example.invalid"),
                            login(http, api, "technician@example.invalid"),
                            login(http, api, "colleague@example.invalid")));
        });
    }

    @Test
    void INT04_plannedWorkOrderReachesOnlyItsTechnicianAtTheNextSync() throws Exception {
        withSite(site -> {
            String id = site.create();
            assertThat(site.assigned(site.technicianToken())).isEmpty();
            Instant before = Instant.now().truncatedTo(ChronoUnit.MICROS);

            var planned = site.plan(id, site.technician(), JUNE, 0);
            assertThat(planned.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<String>read(planned.body(), "$.status")).isEqualTo("PLANNED");
            assertThat(JsonPath.<String>read(planned.body(), "$.assigneeId"))
                    .isEqualTo(site.technician().toString());
            assertThat(JsonPath.<String>read(planned.body(), "$.plannedAt")).isEqualTo(JUNE);
            assertThat(JsonPath.<Integer>read(planned.body(), "$.version")).isEqualTo(1);
            assertThat(site.call("GET", "work-orders/" + id, site.managerToken(), null).body())
                    .isEqualTo(planned.body());
            String snapshot =
                    site.call("GET", "sync/bootstrap", site.technicianToken(), null).body();
            assertThat(JsonPath.<List<String>>read(snapshot, "$.workOrders[*].id"))
                    .containsExactly(id);
            assertThat(JsonPath.<Integer>read(snapshot, "$.workOrders[0].version")).isZero();
            assertThat(JsonPath.<String>read(snapshot, "$.workOrders[0].equipmentName"))
                    .isEqualTo(
                            site.jdbc()
                                    .queryForObject(
                                            "SELECT name FROM siyana.equipment WHERE id = ?",
                                            String.class,
                                            site.machine()));
            assertThat(site.assigned(site.colleagueToken())).isEmpty();
            assertThat(site.note(site.technicianToken(), id).statusCode()).isEqualTo(200);

            // A reassignment also carries the machine's current name.
            site.jdbc()
                    .update(
                            "UPDATE siyana.equipment SET name = 'Presse fictive' WHERE id = ?",
                            site.machine());
            var reassigned = site.plan(id, site.colleague(), JULY, 1);
            assertThat(reassigned.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<String>read(reassigned.body(), "$.status")).isEqualTo("PLANNED");
            assertThat(JsonPath.<String>read(reassigned.body(), "$.plannedAt")).isEqualTo(JULY);
            assertThat(JsonPath.<Integer>read(reassigned.body(), "$.version")).isEqualTo(2);
            assertThat(site.assigned(site.technicianToken())).isEmpty();
            assertThat(site.assigned(site.colleagueToken())).containsExactly(id);
            assertThat(
                            JsonPath.<List<String>>read(
                                    site.call("GET", "sync/bootstrap", site.colleagueToken(), null)
                                            .body(),
                                    "$.workOrders[*].equipmentName"))
                    .containsExactly("Presse fictive");
            // The former technician's new notes are refused and stay on the phone (CDC 9.7).
            assertProblem(site.note(site.technicianToken(), id), 404, "WORK_ORDER_NOT_FOUND");
            assertThat(site.note(site.colleagueToken(), id).statusCode()).isEqualTo(200);

            var events = site.events(id);
            assertThat(events)
                    .extracting(event -> event.get("action"))
                    .containsExactly("WORK_ORDER_PLANNED", "WORK_ORDER_REASSIGNED");
            assertThat(events)
                    .allSatisfy(event -> {
                        assertThat(event.get("actor_id")).isEqualTo(site.manager());
                        assertThat(((Timestamp) event.get("occurred_at")).toInstant())
                                .isBetween(before, Instant.now());
                    });
            String details = (String) events.get(1).get("details");
            assertThat(JsonPath.<String>read(details, "$.technicianId"))
                    .isEqualTo(site.colleague().toString());
            assertThat(JsonPath.<String>read(details, "$.plannedAt")).isEqualTo(JULY);
            assertThat(JsonPath.<String>read(details, "$.status")).isEqualTo("PLANNED");
        });
    }

    @Test
    void INT04_onlyActiveTechniciansOfTheSiteCanBeAssigned() throws Exception {
        withSite(site -> {
            var jdbc = site.jdbc();
            UUID operator = account(jdbc, "operator@example.invalid", "OPERATOR");
            UUID elsewhere = account(jdbc, "rabat.technician@example.invalid", "TECHNICIAN");
            UUID disabled = account(jdbc, "disabled@example.invalid", "TECHNICIAN");
            assign(jdbc, operator, site.siteId());
            assign(jdbc, elsewhere, site(jdbc, "RAB"));
            assign(jdbc, disabled, site.siteId());
            jdbc.update("UPDATE siyana.users SET enabled = false WHERE id = ?", disabled);
            String id = site.create();
            var unknown = site.plan(id, UUID.randomUUID(), JUNE, 0);
            assertProblem(unknown, 404, "TECHNICIAN_NOT_FOUND");
            for (UUID refused : List.of(operator, elsewhere, disabled, site.manager())) {
                assertThat(site.plan(id, refused, JUNE, 0).body()).isEqualTo(unknown.body());
            }
            String valid =
                    "{\"technicianId\":\"%s\",\"plannedAt\":\"%s\",\"version\":0}"
                            .formatted(site.technician(), JUNE);
            for (String invalid :
                    List.of(
                            "",
                            "{",
                            "{}",
                            valid.replace(",\"version\":0", ""),
                            valid.replace("}", ",\"status\":\"PLANNED\"}"),
                            valid.replace("{", "{\"version\":0,"),
                            valid.replace(":0}", ":-1}"),
                            valid.replace(":0}", ":\"0\"}"),
                            valid.replace(":0}", ":0.5}"),
                            valid.replace(":0}", ":null}"),
                            valid.replace("07:00:00Z", "07:00:00+01:00"),
                            valid.replace(site.technician().toString(), "1-1-1-1-1"))) {
                assertProblem(
                        site.call(
                                "PUT",
                                "work-orders/" + id + "/assignment",
                                site.managerToken(),
                                invalid),
                        400,
                        "INVALID_REQUEST");
            }
            assertProblem(
                    site.call(
                            "PUT", "work-orders/not-a-uuid/assignment", site.managerToken(), valid),
                    400,
                    "INVALID_REQUEST");
            assertThat(site.state(id).get("status")).isEqualTo("NEW");
            assertThat(site.state(id).get("version")).isEqualTo(0L);
            assertThat(site.events(id)).isEmpty();
            assertThat(site.assigned(site.technicianToken())).isEmpty();

            assertThat(site.plan(id, site.technician(), JUNE, 0).statusCode()).isEqualTo(200);
            var before = site.state(id);
            var stale = site.plan(id, site.colleague(), JULY, 0);
            assertProblem(stale, 409, "VERSION_CONFLICT");
            assertThat(JsonPath.<String>read(stale.body(), "$.currentStatus")).isEqualTo("PLANNED");
            assertThat(JsonPath.<Integer>read(stale.body(), "$.currentVersion")).isEqualTo(1);
            assertThat(site.state(id)).isEqualTo(before);
            assertThat(site.events(id)).hasSize(1);
            assertThat(site.assigned(site.colleagueToken())).isEmpty();
        });
    }

    @Test
    void NFRSEC01_planningStaysWithinTheManagerRoleAndSites() throws Exception {
        withSite(site -> {
            var jdbc = site.jdbc();
            UUID rabat = site(jdbc, "RAB");
            assign(
                    jdbc,
                    account(jdbc, "rabat.manager@example.invalid", "MAINTENANCE_MANAGER"),
                    rabat);
            account(jdbc, "admin@example.invalid", "ADMIN");
            String rabatToken = login(site.http(), site.api(), "rabat.manager@example.invalid");
            String adminToken = login(site.http(), site.api(), "admin@example.invalid");
            String id = site.create();
            String unknownId = UUID.randomUUID().toString();

            // Another site's OT and an unknown id get the same answer, apart from the echoed path.
            var unknown = site.plan(rabatToken, unknownId, site.technician(), JUNE, 0);
            assertProblem(unknown, 404, "WORK_ORDER_NOT_FOUND");
            assertThat(
                            site.plan(rabatToken, id, site.technician(), JUNE, 0)
                                    .body()
                                    .replace(id, unknownId))
                    .isEqualTo(unknown.body());
            for (String token : List.of(site.technicianToken(), adminToken)) {
                var denied = site.call("PUT", "work-orders/" + id + "/assignment", token, "{");
                assertProblem(denied, 403, "ACCESS_DENIED");
            }
            var anonymous = site.plan(null, id, site.technician(), JUNE, 0);
            assertProblem(anonymous, 401, "SESSION_REJECTED");

            // Site assignments are read on every request, and a concurrent removal is waited for.
            unassign(jdbc, site.manager(), site.siteId());
            assertProblem(site.plan(id, site.technician(), JUNE, 0), 404, "WORK_ORDER_NOT_FOUND");
            assign(jdbc, site.manager(), site.siteId());
            assertProblem(
                    sendDuringSiteRemoval(
                            jdbc,
                            site.manager(),
                            site.siteId(),
                            () -> site.plan(id, site.technician(), JUNE, 0)),
                    404,
                    "WORK_ORDER_NOT_FOUND");
            assign(jdbc, site.manager(), site.siteId());
            assertProblem(
                    sendDuringSiteRemoval(
                            jdbc,
                            site.technician(),
                            site.siteId(),
                            () -> site.plan(id, site.technician(), JUNE, 0)),
                    404,
                    "TECHNICIAN_NOT_FOUND");
            assertThat(site.state(id).get("status")).isEqualTo("NEW");
            assertThat(site.events(id)).isEmpty();

            assertThat(site.plan(id, site.colleague(), JUNE, 0).statusCode()).isEqualTo(200);
            // ADMIN holds no business right, so the administration trail omits OT events.
            var trail = site.call("GET", "admin/audit-events", adminToken, null);
            assertThat(trail.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<List<String>>read(trail.body(), "$.items[*].resourceType"))
                    .doesNotContain("WORK_ORDER");
        });
    }

    @Test
    void INT04_managersListTheirWorkOrdersByStateAndDueDate() throws Exception {
        withSite(site -> {
            var jdbc = site.jdbc();
            String later = site.create();
            String urgent = site.create();
            String planned = site.create();
            jdbc.update(
                    "UPDATE siyana.work_orders SET due_at = '2027-06-02T00:00:00Z' WHERE id = ?",
                    UUID.fromString(urgent));
            assertThat(site.plan(planned, site.technician(), JUNE, 0).statusCode()).isEqualTo(200);

            var fresh = site.call("GET", "work-orders?status=NEW", site.managerToken(), null);
            assertThat(fresh.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<List<String>>read(fresh.body(), "$[*].id"))
                    .containsExactly(urgent, later);
            String one =
                    site.call("GET", "work-orders/" + planned, site.managerToken(), null).body();
            assertThat(
                            site.call(
                                            "GET",
                                            "work-orders?status=PLANNED",
                                            site.managerToken(),
                                            null)
                                    .body())
                    .isEqualTo("[" + one + "]");
            for (String invalid : List.of("", "?status=", "?status=new", "?status=CLOSED")) {
                assertProblem(
                        site.call("GET", "work-orders" + invalid, site.managerToken(), null),
                        400,
                        "INVALID_REQUEST");
            }
        });
    }

    @Test
    void INT04_assignableTechniciansAreExactlyThoseThePlanningAccepts() throws Exception {
        withSite(site -> {
            var jdbc = site.jdbc();
            UUID elsewhere = account(jdbc, "rabat.technician@example.invalid", "TECHNICIAN");
            UUID disabled = account(jdbc, "disabled@example.invalid", "TECHNICIAN");
            assign(jdbc, account(jdbc, "operator@example.invalid", "OPERATOR"), site.siteId());
            assign(jdbc, elsewhere, site(jdbc, "RAB"));
            assign(jdbc, disabled, site.siteId());
            jdbc.update("UPDATE siyana.users SET enabled = false WHERE id = ?", disabled);
            String path = "work-orders/" + site.create() + "/technicians";

            var found = site.call("GET", path, site.managerToken(), null);
            assertThat(found.statusCode()).isEqualTo(200);
            assertThat(found.body())
                    .isEqualTo(
                            "[{\"id\":\"%s\",\"email\":\"colleague@example.invalid\"},{\"id\":\"%s\",\"email\":\"technician@example.invalid\"}]"
                                    .formatted(site.colleague(), site.technician()));
            unassign(jdbc, site.technician(), site.siteId());
            assertThat(
                            JsonPath.<List<String>>read(
                                    site.call("GET", path, site.managerToken(), null).body(),
                                    "$[*].id"))
                    .containsExactly(site.colleague().toString());
            assertProblem(
                    site.call(
                            "GET", "work-orders/not-a-uuid/technicians", site.managerToken(), null),
                    400,
                    "INVALID_REQUEST");
        });
    }

    @Test
    void NFRSEC01_workOrderListsStayWithinTheManagerRoleAndSites() throws Exception {
        withSite(site -> {
            var jdbc = site.jdbc();
            assign(
                    jdbc,
                    account(jdbc, "rabat.manager@example.invalid", "MAINTENANCE_MANAGER"),
                    site(jdbc, "RAB"));
            account(jdbc, "admin@example.invalid", "ADMIN");
            String rabatToken = login(site.http(), site.api(), "rabat.manager@example.invalid");
            String adminToken = login(site.http(), site.api(), "admin@example.invalid");
            String id = site.create();
            String unknownId = UUID.randomUUID().toString();
            String list = "work-orders?status=NEW";
            String technicians = "work-orders/" + id + "/technicians";

            assertThat(site.call("GET", list, rabatToken, null).body()).isEqualTo("[]");
            var unknown = site.call("GET", technicians.replace(id, unknownId), rabatToken, null);
            assertProblem(unknown, 404, "WORK_ORDER_NOT_FOUND");
            assertThat(
                            site.call("GET", technicians, rabatToken, null)
                                    .body()
                                    .replace(id, unknownId))
                    .isEqualTo(unknown.body());
            for (String path : List.of(list, technicians)) {
                assertProblem(site.call("GET", path, null, null), 401, "SESSION_REJECTED");
                for (String token : List.of(site.technicianToken(), adminToken)) {
                    assertProblem(site.call("GET", path, token, null), 403, "ACCESS_DENIED");
                }
            }
            unassign(jdbc, site.manager(), site.siteId());
            assertThat(site.call("GET", list, site.managerToken(), null).body()).isEqualTo("[]");
            assertProblem(
                    site.call("GET", technicians, site.managerToken(), null),
                    404,
                    "WORK_ORDER_NOT_FOUND");
        });
    }

    @Test
    void INT04_concurrentPlanningsOnOneVersionLetExactlyOneWin() throws Exception {
        withSite(site -> {
            String id = site.create();
            List<HttpResponse<String>> responses = new ArrayList<>();
            // A held row lock makes both commands wait, then race on version 0.
            try (var pool = Executors.newFixedThreadPool(2);
                    var connection = site.jdbc().getDataSource().getConnection()) {
                connection.setAutoCommit(false);
                try (var lock =
                        connection.prepareStatement(
                                "SELECT 1 FROM siyana.work_orders WHERE id = ? FOR UPDATE")) {
                    lock.setObject(1, UUID.fromString(id));
                    lock.executeQuery().close();
                }
                var plannings =
                        List.of(site.technician(), site.colleague()).stream()
                                .map(assignee ->
                                        CompletableFuture.supplyAsync(
                                                () -> {
                                                    try {
                                                        return site.plan(id, assignee, JUNE, 0);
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
                for (var planning : plannings) {
                    responses.add(planning.get(30, TimeUnit.SECONDS));
                }
            }
            assertThat(responses)
                    .extracting(HttpResponse::statusCode)
                    .containsExactlyInAnyOrder(200, 409);
            var winner =
                    responses.stream().filter(r -> r.statusCode() == 200).findFirst().orElseThrow();
            var loser =
                    responses.stream().filter(r -> r.statusCode() == 409).findFirst().orElseThrow();
            assertProblem(loser, 409, "VERSION_CONFLICT");
            assertThat(JsonPath.<Integer>read(loser.body(), "$.currentVersion")).isEqualTo(1);
            assertThat(site.state(id).get("version")).isEqualTo(1L);
            assertThat(site.events(id)).hasSize(1);
            UUID assignee = UUID.fromString(JsonPath.read(winner.body(), "$.assigneeId"));
            assertThat(
                            site.jdbc()
                                    .queryForObject(
                                            "SELECT account_id FROM siyana.sync_work_order WHERE id = ?",
                                            UUID.class,
                                            UUID.fromString(id)))
                    .isEqualTo(assignee);
        });
    }
}
