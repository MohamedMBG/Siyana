package ma.siyana.workorders;

import static ma.siyana.assets.SiteIntegrationTest.account;
import static ma.siyana.assets.SiteIntegrationTest.assertProblem;
import static ma.siyana.assets.SiteIntegrationTest.assign;
import static ma.siyana.assets.SiteIntegrationTest.equipment;
import static ma.siyana.assets.SiteIntegrationTest.line;
import static ma.siyana.assets.SiteIntegrationTest.login;
import static ma.siyana.assets.SiteIntegrationTest.run;
import static ma.siyana.assets.SiteIntegrationTest.send;
import static ma.siyana.assets.SiteIntegrationTest.sendDuringSiteRemoval;
import static ma.siyana.assets.SiteIntegrationTest.site;
import static ma.siyana.assets.SiteIntegrationTest.unassign;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jayway.jsonpath.JsonPath;
import java.net.http.HttpClient;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

class WorkOrderRequestIntegrationTest {
    private static final String DUE = "2027-01-10T06:30:00Z";

    @Test
    void INT03_workOrdersAnswerAnAcceptedRequestOnItsMachine() throws Exception {
        run((jdbc, http, api) -> {
            UUID site = site(jdbc, "CAS");
            UUID cell = line(jdbc, site, "CAS-L1");
            UUID machine = equipment(jdbc, site, cell);
            UUID otherMachine = equipment(jdbc, site, cell);
            UUID operator = account(jdbc, "operator@example.invalid", "OPERATOR");
            UUID manager = account(jdbc, "manager@example.invalid", "MAINTENANCE_MANAGER");
            UUID technician = account(jdbc, "technician@example.invalid", "TECHNICIAN");
            UUID admin = account(jdbc, "admin@example.invalid", "ADMIN");
            for (UUID assigned : List.of(operator, manager, technician, admin)) {
                assign(jdbc, assigned, site);
            }
            String operatorToken = login(http, api, "operator@example.invalid");
            String managerToken = login(http, api, "manager@example.invalid");
            String orders = api + "work-orders";
            String requests = api + "intervention-requests";
            String accepted = submit(http, requests, operatorToken, machine);
            String submitted = submit(http, requests, operatorToken, machine);
            String rejected = submit(http, requests, operatorToken, machine);
            decide(http, requests, managerToken, accepted, "/accept");
            decide(http, requests, managerToken, rejected, "/reject");
            // R01: accepting a DI creates no OT.
            assertThat(count(jdbc)).isZero();

            // A complex failure: two OT answer the same accepted DI (CDC section 8).
            for (String priority : List.of("CRITICAL", "HIGH")) {
                var created =
                        send(
                                http,
                                "POST",
                                orders,
                                managerToken,
                                body(machine, "CORRECTIVE", priority, accepted));
                assertThat(created.statusCode()).isEqualTo(201);
                assertThat(JsonPath.<String>read(created.body(), "$.requestId"))
                        .isEqualTo(accepted);
                assertThat(JsonPath.<String>read(created.body(), "$.equipmentId"))
                        .isEqualTo(machine.toString());
                assertThat(JsonPath.<String>read(created.body(), "$.status")).isEqualTo("NEW");
                assertThat(JsonPath.<String>read(created.body(), "$.createdBy"))
                        .isEqualTo(manager.toString());
                var read =
                        send(
                                http,
                                "GET",
                                orders + "/" + JsonPath.read(created.body(), "$.id"),
                                managerToken,
                                null);
                assertThat(read.body()).isEqualTo(created.body());
            }
            assertThat(linked(jdbc, accepted)).isEqualTo(2);

            // Only an accepted DI leads to an OT; the DI keeps its decision.
            for (String pending : List.of(submitted, rejected)) {
                assertProblem(
                        send(
                                http,
                                "POST",
                                orders,
                                managerToken,
                                body(machine, "CORRECTIVE", "HIGH", pending)),
                        409,
                        "REQUEST_NOT_ACCEPTED");
            }
            assertThat(
                            JsonPath.<String>read(
                                    send(
                                                    http,
                                                    "GET",
                                                    requests + "/" + submitted,
                                                    managerToken,
                                                    null)
                                            .body(),
                                    "$.status"))
                    .isEqualTo("SUBMITTED");
            assertProblem(
                    send(
                            http,
                            "POST",
                            orders,
                            managerToken,
                            body(otherMachine, "CORRECTIVE", "HIGH", accepted)),
                    400,
                    "REQUEST_EQUIPMENT_MISMATCH");
            assertProblem(
                    send(
                            http,
                            "POST",
                            orders,
                            managerToken,
                            body(machine, "CORRECTIVE", "HIGH", UUID.randomUUID().toString())),
                    404,
                    "REQUEST_NOT_FOUND");

            // A DI is a corrective signal: a preventive OT never answers one (ADR-041).
            String valid = body(machine, "CORRECTIVE", "HIGH", accepted);
            for (String invalid :
                    List.of(
                            valid.replace("CORRECTIVE", "PREVENTIVE"),
                            valid.replace("\"" + accepted + "\"", "null"),
                            valid.replace(accepted, "not-a-uuid"),
                            valid.replace("\"" + accepted + "\"", "1"),
                            valid.replace("}", ",\"episodeId\":\"" + accepted + "\"}"))) {
                assertProblem(
                        send(http, "POST", orders, managerToken, invalid), 400, "INVALID_REQUEST");
            }
            // Bodies are read after the role check (ADR-031).
            for (String email : List.of("technician@example.invalid", "admin@example.invalid")) {
                assertProblem(
                        send(http, "POST", orders, login(http, api, email), valid),
                        403,
                        "ACCESS_DENIED");
            }
            assertThat(count(jdbc)).isEqualTo(2);
        });
    }

    @Test
    void SOC02_requestsOfAnotherSiteAreAnsweredAsUnknownWhenCreatingWorkOrders() throws Exception {
        run((jdbc, http, api) -> {
            UUID casablanca = site(jdbc, "CAS");
            UUID rabat = site(jdbc, "RAB");
            UUID casablancaMachine = equipment(jdbc, casablanca, line(jdbc, casablanca, "CAS-L1"));
            UUID rabatMachine = equipment(jdbc, rabat, line(jdbc, rabat, "RAB-L1"));
            UUID operator = account(jdbc, "operator@example.invalid", "OPERATOR");
            UUID manager = account(jdbc, "cas.manager@example.invalid", "MAINTENANCE_MANAGER");
            UUID rabatManager = account(jdbc, "rab.manager@example.invalid", "MAINTENANCE_MANAGER");
            assign(jdbc, operator, casablanca);
            assign(jdbc, manager, casablanca);
            assign(jdbc, rabatManager, rabat);
            String managerToken = login(http, api, "cas.manager@example.invalid");
            String rabatToken = login(http, api, "rab.manager@example.invalid");
            String orders = api + "work-orders";
            String requests = api + "intervention-requests";
            String id =
                    submit(
                            http,
                            requests,
                            login(http, api, "operator@example.invalid"),
                            casablancaMachine);
            decide(http, requests, managerToken, id, "/accept");
            String unknownId = UUID.randomUUID().toString();
            var unknown =
                    send(
                            http,
                            "POST",
                            orders,
                            rabatToken,
                            body(rabatMachine, "CORRECTIVE", "HIGH", unknownId));
            assertProblem(unknown, 404, "REQUEST_NOT_FOUND");

            // Another site's DI gets the same answer as an unknown one, whatever the machine.
            for (UUID machine : List.of(rabatMachine, casablancaMachine)) {
                var hidden =
                        send(
                                http,
                                "POST",
                                orders,
                                rabatToken,
                                body(machine, "CORRECTIVE", "HIGH", id));
                assertThat(hidden.body()).isEqualTo(unknown.body());
            }

            // Assignments are read on every request, and a concurrent removal is waited for.
            String onCasablanca = body(casablancaMachine, "CORRECTIVE", "HIGH", id);
            unassign(jdbc, manager, casablanca);
            assertThat(send(http, "POST", orders, managerToken, onCasablanca).body())
                    .isEqualTo(unknown.body());
            assign(jdbc, manager, casablanca);
            assertThat(
                            sendDuringSiteRemoval(
                                            jdbc,
                                            manager,
                                            casablanca,
                                            () ->
                                                    send(
                                                            http,
                                                            "POST",
                                                            orders,
                                                            managerToken,
                                                            onCasablanca))
                                    .body())
                    .isEqualTo(unknown.body());
            assertThat(count(jdbc)).isZero();

            // The refusals come from the site scope: the same DI leads to an OT on its own site.
            assign(jdbc, manager, casablanca);
            assertThat(send(http, "POST", orders, managerToken, onCasablanca).statusCode())
                    .isEqualTo(201);
            assertThat(linked(jdbc, id)).isEqualTo(1);
        });
    }

    @Test
    void INT03_databaseKeepsAWorkOrderOnTheSiteAndMachineOfItsRequest() throws Exception {
        run((jdbc, http, api) -> {
            UUID site = site(jdbc, "CAS");
            UUID rabat = site(jdbc, "RAB");
            UUID cell = line(jdbc, site, "CAS-L1");
            UUID machine = equipment(jdbc, site, cell);
            UUID otherMachine = equipment(jdbc, site, cell);
            UUID rabatMachine = equipment(jdbc, rabat, line(jdbc, rabat, "RAB-L1"));
            UUID manager = account(jdbc, "manager@example.invalid", "MAINTENANCE_MANAGER");
            UUID request = UUID.randomUUID();
            jdbc.update(
                    """
                    INSERT INTO siyana.intervention_requests
                        (id, site_id, equipment_id, symptom, severity, machine_stopped, status,
                         requested_by, requested_at, decided_by, decided_at, decision_reason)
                    VALUES (?, ?, ?, 'Fuite', 'HIGH', false, 'ACCEPTED', ?, now(), ?, now(), 'Ok')
                    """,
                    request,
                    site,
                    machine,
                    manager,
                    manager);
            String insert =
                    """
                    INSERT INTO siyana.work_orders
                        (id, site_id, equipment_id, request_id, kind, priority, due_at,
                         created_by, created_at)
                    VALUES (gen_random_uuid(), '%s', '%s', '%s', '%s', 'HIGH', now(), '%s', now())
                    """;
            for (String sql :
                    List.of(
                            insert.formatted(site, otherMachine, request, "CORRECTIVE", manager),
                            insert.formatted(rabat, rabatMachine, request, "CORRECTIVE", manager),
                            insert.formatted(
                                    site, machine, UUID.randomUUID(), "CORRECTIVE", manager),
                            insert.formatted(site, machine, request, "PREVENTIVE", manager))) {
                assertThatThrownBy(() -> jdbc.execute(sql))
                        .isInstanceOf(DataIntegrityViolationException.class);
            }
            jdbc.execute(insert.formatted(site, machine, request, "CORRECTIVE", manager));
            jdbc.execute(insert.formatted(site, machine, request, "CORRECTIVE", manager));
            assertThat(linked(jdbc, request.toString())).isEqualTo(2);
        });
    }

    private static String body(UUID equipment, String kind, String priority, String requestId) {
        return ("{\"equipmentId\":\"%s\",\"kind\":\"%s\",\"priority\":\"%s\",\"dueAt\":\"%s\","
                        + "\"requestId\":\"%s\"}")
                .formatted(equipment, kind, priority, DUE, requestId);
    }

    private static String submit(HttpClient http, String requests, String token, UUID machine)
            throws Exception {
        var submitted =
                send(
                        http,
                        "POST",
                        requests,
                        token,
                        ("{\"equipmentId\":\"%s\",\"symptom\":\"Arrêt répété du tapis\","
                                        + "\"severity\":\"HIGH\",\"machineStopped\":false,"
                                        + "\"stoppedAt\":null}")
                                .formatted(machine));
        assertThat(submitted.statusCode()).isEqualTo(201);
        return JsonPath.read(submitted.body(), "$.id");
    }

    private static void decide(
            HttpClient http, String requests, String token, String id, String decision)
            throws Exception {
        var decided =
                send(
                        http,
                        "POST",
                        requests + "/" + id + decision,
                        token,
                        "{\"reason\":\"Panne confirmée\"}");
        assertThat(decided.statusCode()).isEqualTo(200);
    }

    private static int count(JdbcTemplate jdbc) {
        return jdbc.queryForObject("SELECT count(*) FROM siyana.work_orders", Integer.class);
    }

    private static int linked(JdbcTemplate jdbc, String request) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM siyana.work_orders WHERE request_id = CAST(? AS uuid)",
                Integer.class,
                request);
    }
}
