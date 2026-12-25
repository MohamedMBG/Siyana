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

import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class WorkOrderIntegrationTest {
    @Test
    void INT03_managersCreateCorrectiveAndPreventiveWorkOrdersWithoutRequest() throws Exception {
        run((jdbc, http, api) -> {
            UUID site = site(jdbc, "CAS");
            UUID machine = equipment(jdbc, site, line(jdbc, site, "CAS-L1"));
            UUID manager = account(jdbc, "manager@example.invalid", "MAINTENANCE_MANAGER");
            UUID admin = account(jdbc, "admin@example.invalid", "ADMIN");
            UUID technician = account(jdbc, "technician@example.invalid", "TECHNICIAN");
            for (UUID assigned : List.of(manager, admin, technician)) {
                assign(jdbc, assigned, site);
            }
            String managerToken = login(http, api, "manager@example.invalid");
            String adminToken = login(http, api, "admin@example.invalid");
            String technicianToken = login(http, api, "technician@example.invalid");
            String orders = api + "work-orders";

            // A preventive OT is created without any DI.
            Instant before = Instant.now().truncatedTo(ChronoUnit.MICROS);
            var preventive =
                    send(
                            http,
                            "POST",
                            orders,
                            managerToken,
                            body(machine, "PREVENTIVE", "NORMAL", "2027-01-15T08:00:00.123456Z"));
            Instant after = Instant.now();
            assertThat(preventive.statusCode()).isEqualTo(201);
            String id = JsonPath.read(preventive.body(), "$.id");
            assertThat(JsonPath.<String>read(preventive.body(), "$.siteId"))
                    .isEqualTo(site.toString());
            assertThat(JsonPath.<String>read(preventive.body(), "$.equipmentId"))
                    .isEqualTo(machine.toString());
            assertThat(JsonPath.<String>read(preventive.body(), "$.kind")).isEqualTo("PREVENTIVE");
            assertThat(JsonPath.<String>read(preventive.body(), "$.priority")).isEqualTo("NORMAL");
            assertThat(JsonPath.<String>read(preventive.body(), "$.dueAt"))
                    .isEqualTo("2027-01-15T08:00:00.123456Z");
            assertThat(JsonPath.<String>read(preventive.body(), "$.status")).isEqualTo("NEW");
            assertThat(JsonPath.<String>read(preventive.body(), "$.requestId")).isNull();
            assertThat(JsonPath.<Integer>read(preventive.body(), "$.version")).isZero();
            assertThat(JsonPath.<String>read(preventive.body(), "$.createdBy"))
                    .isEqualTo(manager.toString());
            assertThat(Instant.parse(JsonPath.read(preventive.body(), "$.createdAt")))
                    .isBetween(before, after);
            var read = send(http, "GET", orders + "/" + id, managerToken, null);
            assertThat(read.statusCode()).isEqualTo(200);
            assertThat(read.body()).isEqualTo(preventive.body());

            for (String priority : List.of("LOW", "NORMAL", "HIGH", "CRITICAL")) {
                var corrective =
                        send(
                                http,
                                "POST",
                                orders,
                                managerToken,
                                body(machine, "CORRECTIVE", priority, "2027-01-10T06:30:00Z"));
                assertThat(corrective.statusCode()).isEqualTo(201);
                var stored =
                        send(
                                http,
                                "GET",
                                orders + "/" + JsonPath.read(corrective.body(), "$.id"),
                                managerToken,
                                null);
                assertThat(stored.body()).isEqualTo(corrective.body());
                assertThat(JsonPath.<String>read(stored.body(), "$.kind")).isEqualTo("CORRECTIVE");
                assertThat(JsonPath.<String>read(stored.body(), "$.priority")).isEqualTo(priority);
                assertThat(JsonPath.<String>read(stored.body(), "$.dueAt"))
                        .isEqualTo("2027-01-10T06:30:00Z");
                assertThat(JsonPath.<String>read(stored.body(), "$.createdBy"))
                        .isEqualTo(manager.toString());
            }
            assertThat(count(jdbc)).isEqualTo(5);

            String valid = body(machine, "CORRECTIVE", "HIGH", "2027-01-10T06:30:00Z");
            for (String invalid :
                    List.of(
                            "",
                            "{",
                            "[]",
                            "null",
                            "{}",
                            valid.replace(",\"dueAt\":\"2027-01-10T06:30:00Z\"", ""),
                            valid.replace("}", ",\"createdBy\":\"" + technician + "\"}"),
                            valid.replace("}", ",\"requestId\":null}"),
                            valid.replace("{", "{\"kind\":\"PREVENTIVE\","),
                            valid.replace("CORRECTIVE", "corrective"),
                            valid.replace("CORRECTIVE", "INSPECTION"),
                            valid.replace("\"CORRECTIVE\"", "1"),
                            valid.replace("\"HIGH\"", "null"),
                            valid.replace("HIGH", "URGENT"),
                            valid.replace("06:30:00Z", "06:30:00+01:00"),
                            valid.replace("06:30:00Z", "06:30:00"),
                            valid.replace("06:30:00Z", "06:30:00.1234567Z"),
                            valid.replace("2027-01-10", "2027-02-30"),
                            valid.replace("2027-01-10T06:30:00Z", "2027-01-10"),
                            valid.replace("\"2027-01-10T06:30:00Z\"", "1799562600"),
                            valid.replace(machine.toString(), "not-a-uuid"),
                            valid.replace("\"" + machine + "\"", "null"),
                            valid.replace(machine.toString(), "1-1-1-1-1"))) {
                assertProblem(
                        send(http, "POST", orders, managerToken, invalid), 400, "INVALID_REQUEST");
            }
            assertProblem(
                    send(
                            http,
                            "POST",
                            orders,
                            managerToken,
                            body(UUID.randomUUID(), "CORRECTIVE", "HIGH", "2027-01-10T06:30:00Z")),
                    404,
                    "EQUIPMENT_NOT_FOUND");
            assertThat(count(jdbc)).isEqualTo(5);

            var unauthenticated = send(http, "POST", orders, null, valid);
            assertProblem(unauthenticated, 401, "SESSION_REJECTED");
            assertThat(unauthenticated.headers().firstValue("WWW-Authenticate"))
                    .contains("Bearer realm=\"siyana\"");
            assertProblem(send(http, "POST", orders, null, "{"), 401, "SESSION_REJECTED");
            assertProblem(
                    send(http, "GET", orders + "/" + id, null, null), 401, "SESSION_REJECTED");
            // ADMIN alone grants no business right (ADR-031); bodies are read after the role check.
            for (String token : List.of(adminToken, technicianToken)) {
                assertProblem(send(http, "POST", orders, token, valid), 403, "ACCESS_DENIED");
                assertProblem(send(http, "POST", orders, token, "{"), 403, "ACCESS_DENIED");
                var denied = send(http, "GET", orders + "/" + id, token, null);
                assertProblem(denied, 403, "ACCESS_DENIED");
                assertThat(denied.body()).doesNotContain(site.toString(), machine.toString());
                assertProblem(
                        send(http, "GET", orders + "/not-a-uuid", token, null),
                        403,
                        "ACCESS_DENIED");
            }
            assertThat(count(jdbc)).isEqualTo(5);

            assertProblem(
                    send(http, "GET", orders + "/not-a-uuid", managerToken, null),
                    400,
                    "INVALID_REQUEST");
            assertProblem(
                    send(http, "GET", orders + "/" + UUID.randomUUID(), managerToken, null),
                    404,
                    "WORK_ORDER_NOT_FOUND");
        });
    }

    @Test
    void SOC02_workOrdersOfAnotherSiteAreAnsweredAsUnknown() throws Exception {
        run((jdbc, http, api) -> {
            UUID casablanca = site(jdbc, "CAS");
            UUID rabat = site(jdbc, "RAB");
            UUID casablancaMachine = equipment(jdbc, casablanca, line(jdbc, casablanca, "CAS-L1"));
            UUID rabatMachine = equipment(jdbc, rabat, line(jdbc, rabat, "RAB-L1"));
            UUID casablancaManager =
                    account(jdbc, "cas.manager@example.invalid", "MAINTENANCE_MANAGER");
            UUID rabatManager = account(jdbc, "rab.manager@example.invalid", "MAINTENANCE_MANAGER");
            UUID technician = account(jdbc, "technician@example.invalid", "TECHNICIAN");
            assign(jdbc, casablancaManager, casablanca);
            assign(jdbc, rabatManager, rabat);
            assign(jdbc, technician, casablanca);
            String casablancaToken = login(http, api, "cas.manager@example.invalid");
            String rabatToken = login(http, api, "rab.manager@example.invalid");
            String technicianToken = login(http, api, "technician@example.invalid");
            String orders = api + "work-orders";
            String onCasablanca =
                    body(casablancaMachine, "CORRECTIVE", "CRITICAL", "2027-01-10T06:30:00Z");

            var created = send(http, "POST", orders, casablancaToken, onCasablanca);
            assertThat(created.statusCode()).isEqualTo(201);
            String id = JsonPath.read(created.body(), "$.id");
            String order = orders + "/" + id;
            String unknownId = UUID.randomUUID().toString();
            var unknown = send(http, "GET", orders + "/" + unknownId, rabatToken, null);
            assertProblem(unknown, 404, "WORK_ORDER_NOT_FOUND");

            // Another site's OT and an unknown id get the same answer, apart from the echoed path.
            var hidden = send(http, "GET", order, rabatToken, null);
            assertProblem(hidden, 404, "WORK_ORDER_NOT_FOUND");
            assertThat(hidden.body().replace(id, unknownId)).isEqualTo(unknown.body());
            var foreignMachine = send(http, "POST", orders, rabatToken, onCasablanca);
            assertProblem(foreignMachine, 404, "EQUIPMENT_NOT_FOUND");
            assertThat(foreignMachine.body())
                    .isEqualTo(
                            send(
                                            http,
                                            "POST",
                                            orders,
                                            rabatToken,
                                            onCasablanca.replace(
                                                    casablancaMachine.toString(),
                                                    UUID.randomUUID().toString()))
                                    .body());
            var technicianView = send(http, "GET", order, technicianToken, null);
            assertProblem(technicianView, 403, "ACCESS_DENIED");
            assertThat(technicianView.body())
                    .doesNotContain(casablanca.toString(), casablancaMachine.toString());
            assertThat(count(jdbc)).isEqualTo(1);

            // Assignments are read on every request, so a removal applies to the open session.
            unassign(jdbc, casablancaManager, casablanca);
            var removed = send(http, "GET", order, casablancaToken, null);
            assertProblem(removed, 404, "WORK_ORDER_NOT_FOUND");
            assertThat(removed.body()).isEqualTo(hidden.body());
            assertProblem(
                    send(http, "POST", orders, casablancaToken, onCasablanca),
                    404,
                    "EQUIPMENT_NOT_FOUND");
            assign(jdbc, casablancaManager, casablanca);
            assertThat(send(http, "GET", order, casablancaToken, null).body())
                    .isEqualTo(created.body());

            // A creation that meets an uncommitted site removal waits for it, then is refused.
            assertProblem(
                    sendDuringSiteRemoval(
                            jdbc,
                            casablancaManager,
                            casablanca,
                            () -> send(http, "POST", orders, casablancaToken, onCasablanca)),
                    404,
                    "EQUIPMENT_NOT_FOUND");
            assertThat(count(jdbc)).isEqualTo(1);

            // The refusals come from the site scope: the same manager creates on a machine of their
            // site.
            var ownMachine =
                    send(
                            http,
                            "POST",
                            orders,
                            rabatToken,
                            body(rabatMachine, "CORRECTIVE", "LOW", "2027-01-10T06:30:00Z"));
            assertThat(ownMachine.statusCode()).isEqualTo(201);
            assertThat(count(jdbc)).isEqualTo(2);
        });
    }

    private static String body(UUID equipment, String kind, String priority, String dueAt) {
        return "{\"equipmentId\":\"%s\",\"kind\":\"%s\",\"priority\":\"%s\",\"dueAt\":\"%s\"}"
                .formatted(equipment, kind, priority, dueAt);
    }

    private static int count(JdbcTemplate jdbc) {
        return jdbc.queryForObject("SELECT count(*) FROM siyana.work_orders", Integer.class);
    }
}
