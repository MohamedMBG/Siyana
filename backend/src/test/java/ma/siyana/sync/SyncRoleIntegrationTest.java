package ma.siyana.sync;

import static ma.siyana.assets.SiteIntegrationTest.account;
import static ma.siyana.assets.SiteIntegrationTest.assertProblem;
import static ma.siyana.assets.SiteIntegrationTest.assign;
import static ma.siyana.assets.SiteIntegrationTest.equipment;
import static ma.siyana.assets.SiteIntegrationTest.line;
import static ma.siyana.assets.SiteIntegrationTest.login;
import static ma.siyana.assets.SiteIntegrationTest.run;
import static ma.siyana.assets.SiteIntegrationTest.send;
import static ma.siyana.assets.SiteIntegrationTest.sendDuringDelete;
import static ma.siyana.assets.SiteIntegrationTest.site;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class SyncRoleIntegrationTest {
    private static final String STATE =
            """
            SELECT 'report' AS kind, revision::text AS a, operation_id::text AS b, narrative AS c
            FROM siyana.sync_report
            UNION ALL
            SELECT 'order', id::text, account_id::text, version::text FROM siyana.sync_work_order
            UNION ALL
            SELECT 'device', account_id::text, device_id::text, last_registered_at::text
            FROM siyana.sync_devices
            UNION ALL
            SELECT 'clock', revision::text, NULL, NULL FROM siyana.sync_clock
            ORDER BY 1, 2, 3
            """;

    private record Pilot(
            JdbcTemplate jdbc,
            HttpClient http,
            String api,
            UUID site,
            UUID technician,
            UUID order,
            UUID machine,
            String technicianToken,
            String managerToken) {
        HttpResponse<String> call(String method, String path, String token, String body)
                throws Exception {
            return send(http, method, api + path, token, body);
        }

        String note(UUID operation, String narrative) {
            return """
            {"deviceId":"%s","operationId":"%s","workOrderId":"%s","baseVersion":0,"observedAt":"2026-12-24T09:00:00Z","narrative":"%s"}
            """
                    .formatted(
                            UUID.fromString("00000000-0000-4000-8000-000000000001"),
                            operation,
                            order,
                            narrative);
        }

        List<Map<String, Object>> state() {
            return jdbc.queryForList(STATE);
        }

        void replaceRoles(String role) {
            jdbc.update("DELETE FROM siyana.user_roles WHERE user_id = ?", technician);
            jdbc.update(
                    "INSERT INTO siyana.user_roles (user_id, role) VALUES (?, ?)",
                    technician,
                    role);
        }
    }

    private interface PilotScenario {
        void run(Pilot pilot) throws Exception;
    }

    /** One site with a technician holding a planned OT and a manager, both logged in. */
    private static void withPilot(PilotScenario scenario) throws Exception {
        run((jdbc, http, api) -> {
            UUID site = site(jdbc, "CAS");
            UUID machine = equipment(jdbc, site, line(jdbc, site, "CAS-L1"));
            UUID technician = account(jdbc, "technician@example.invalid", "TECHNICIAN");
            UUID manager = account(jdbc, "manager@example.invalid", "MAINTENANCE_MANAGER");
            assign(jdbc, technician, site);
            assign(jdbc, manager, site);
            UUID order = UUID.randomUUID();
            SyncIntegrationTest.workOrder(jdbc, order, site, machine, technician);
            jdbc.update(
                    "INSERT INTO siyana.sync_work_order (id, account_id, equipment_id, equipment_name) VALUES (?, ?, ?, ?)",
                    order,
                    technician,
                    machine,
                    "Fictional press");
            scenario.run(
                    new Pilot(
                            jdbc,
                            http,
                            api,
                            site,
                            technician,
                            order,
                            machine,
                            login(http, api, "technician@example.invalid"),
                            login(http, api, "manager@example.invalid")));
        });
    }

    @Test
    void SOC02_NFRSEC01_syncRoutesNeedTheTechnicianRoleOnEveryRequest() throws Exception {
        withPilot(pilot -> {
            UUID first = UUID.randomUUID();
            var ack =
                    pilot.call(
                            "POST",
                            "sync/operations",
                            pilot.technicianToken(),
                            pilot.note(first, "Fictional check"));
            assertThat(ack.statusCode()).isEqualTo(200);
            String journal =
                    pilot.call("GET", "sync/changes", pilot.technicianToken(), null).body();
            String machines = pilot.call("GET", "equipment", pilot.technicianToken(), null).body();
            assertThat(JsonPath.<List<String>>read(journal, "$.changes[*].narrative"))
                    .containsExactly("Fictional check");
            assertThat(JsonPath.<List<String>>read(machines, "$[*].id"))
                    .containsExactly(pilot.machine().toString());
            var before = pilot.state();
            String fresh = pilot.note(UUID.randomUUID(), "Fictional second check");

            // A manager of the site is refused before any input is read, so malformed input leaks
            // nothing.
            for (var refused :
                    List.of(
                            pilot.call("GET", "sync/changes", pilot.managerToken(), null),
                            pilot.call(
                                    "GET",
                                    "sync/changes?cursor=x&limit=0",
                                    pilot.managerToken(),
                                    null),
                            pilot.call("GET", "equipment", pilot.managerToken(), null),
                            pilot.call("POST", "sync/operations", pilot.managerToken(), fresh),
                            pilot.call("POST", "sync/operations", pilot.managerToken(), "[]"),
                            pilot.call("POST", "sync/operations", pilot.managerToken(), "{"),
                            pilot.call("POST", "sync/operations", pilot.managerToken(), null))) {
                assertProblem(refused, 403, "ACCESS_DENIED");
                assertThat(refused.body())
                        .doesNotContain(
                                "Fictional", pilot.order().toString(), pilot.machine().toString());
            }
            for (var path : List.of("sync/changes", "equipment")) {
                assertProblem(pilot.call("GET", path, null, null), 401, "SESSION_REJECTED");
            }
            for (var body : Arrays.asList(fresh, "{", null)) {
                assertProblem(
                        pilot.call("POST", "sync/operations", null, body), 401, "SESSION_REJECTED");
            }
            for (var body : Arrays.asList("{", "[]", "", null)) {
                assertProblem(
                        pilot.call("POST", "sync/operations", pilot.technicianToken(), body),
                        400,
                        "INVALID_REQUEST");
            }

            var unsupported =
                    HttpRequest.newBuilder(URI.create(pilot.api() + "sync/operations"))
                            .header("Authorization", "Bearer " + pilot.technicianToken())
                            .header("Content-Type", "text/plain")
                            .POST(HttpRequest.BodyPublishers.ofString(fresh))
                            .build();
            assertProblem(
                    pilot.http().send(unsupported, HttpResponse.BodyHandlers.ofString()),
                    415,
                    "INVALID_REQUEST");
            assertThat(pilot.state()).isEqualTo(before);

            // The role is read on every request, so the open session loses access at once.
            pilot.replaceRoles("OPERATOR");
            var replay = pilot.note(first, "Fictional check");
            for (var refused :
                    List.of(
                            pilot.call("GET", "sync/changes", pilot.technicianToken(), null),
                            pilot.call("GET", "equipment", pilot.technicianToken(), null),
                            pilot.call("POST", "sync/operations", pilot.technicianToken(), fresh),
                            pilot.call(
                                    "POST", "sync/operations", pilot.technicianToken(), replay))) {
                assertProblem(refused, 403, "ACCESS_DENIED");
                assertThat(refused.body())
                        .doesNotContain(
                                "Fictional", pilot.order().toString(), pilot.machine().toString());
            }
            assertThat(pilot.state()).isEqualTo(before);

            // Restoring the role restores the same journal, receipts and cursor.
            pilot.replaceRoles("TECHNICIAN");
            assertThat(pilot.call("GET", "sync/changes", pilot.technicianToken(), null).body())
                    .isEqualTo(journal);
            assertThat(pilot.call("GET", "equipment", pilot.technicianToken(), null).body())
                    .isEqualTo(machines);
            assertThat(
                            pilot.call("POST", "sync/operations", pilot.technicianToken(), replay)
                                    .body())
                    .isEqualTo(ack.body());
            var accepted = pilot.call("POST", "sync/operations", pilot.technicianToken(), fresh);
            assertThat((Integer) JsonPath.read(accepted.body(), "$.revision")).isEqualTo(2);
            assertThat(pilot.state()).hasSize(before.size() + 1);
        });
    }

    @Test
    void NFRSEC01_noteWaitsForRoleRevocationAndLeavesNoReceipt() throws Exception {
        withPilot(pilot -> {
            var before = pilot.state();
            var response =
                    sendDuringDelete(
                            pilot.jdbc(),
                            "DELETE FROM siyana.user_roles WHERE user_id = ? AND role = 'TECHNICIAN'",
                            () ->
                                    pilot.call(
                                            "POST",
                                            "sync/operations",
                                            pilot.technicianToken(),
                                            pilot.note(UUID.randomUUID(), "Fictional check")),
                            pilot.technician());
            assertProblem(response, 403, "ACCESS_DENIED");
            assertThat(pilot.state()).isEqualTo(before);
        });
    }
}
