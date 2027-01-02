package ma.siyana.workorders;

import static ma.siyana.assets.SiteIntegrationTest.account;
import static ma.siyana.assets.SiteIntegrationTest.assertProblem;
import static ma.siyana.assets.SiteIntegrationTest.assign;
import static ma.siyana.assets.SiteIntegrationTest.equipment;
import static ma.siyana.assets.SiteIntegrationTest.line;
import static ma.siyana.assets.SiteIntegrationTest.login;
import static ma.siyana.assets.SiteIntegrationTest.run;
import static ma.siyana.assets.SiteIntegrationTest.send;
import static ma.siyana.assets.SiteIntegrationTest.site;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class FailureEpisodeIntegrationTest {
    private static final String START = "2026-08-09T09:00:00Z";
    private static final String REASON = "{\"reason\":\"Arrêt fictif\"}";
    private static final String OPEN =
            "{\"reason\":\"Arrêt fictif\",\"startedAt\":\"" + START + "\"}";

    private record Fixture(
            JdbcTemplate jdbc,
            HttpClient http,
            String api,
            UUID machine,
            UUID other,
            String manager,
            String operator,
            String outside) {
        HttpResponse<String> call(String method, String path, String bearer, String body)
                throws Exception {
            return send(http, method, api + path, bearer, body);
        }

        String request(UUID equipment, boolean stopped) throws Exception {
            var response =
                    call(
                            "POST",
                            "intervention-requests",
                            operator,
                            """
                            {"equipmentId":"%s","symptom":"Arrêt fictif","severity":"HIGH",
                             "machineStopped":%s,"stoppedAt":%s}
                            """
                                    .formatted(
                                            equipment,
                                            stopped,
                                            stopped ? "\"" + START + "\"" : "null"));
            assertThat(response.statusCode()).isEqualTo(201);
            return JsonPath.read(response.body(), "$.id");
        }

        HttpResponse<String> accept(String id, String body) throws Exception {
            return call("POST", "intervention-requests/" + id + "/accept", manager, body);
        }

        String join(String episode) {
            return "{\"reason\":\"Même arrêt\",\"failureEpisodeId\":\"" + episode + "\"}";
        }
    }

    private interface Scenario {
        void run(Fixture f) throws Exception;
    }

    private static void withSite(Scenario scenario) throws Exception {
        run((jdbc, http, api) -> {
            var site = site(jdbc, "PAN");
            var line = line(jdbc, site, "PAN-1");
            var machine = equipment(jdbc, site, line);
            var other = equipment(jdbc, site, line);
            assign(jdbc, account(jdbc, "manager@example.invalid", "MAINTENANCE_MANAGER"), site);
            assign(jdbc, account(jdbc, "operator@example.invalid", "OPERATOR"), site);
            account(jdbc, "outside@example.invalid", "MAINTENANCE_MANAGER");
            scenario.run(
                    new Fixture(
                            jdbc,
                            http,
                            api,
                            machine,
                            other,
                            login(http, api, "manager@example.invalid"),
                            login(http, api, "operator@example.invalid"),
                            login(http, api, "outside@example.invalid")));
        });
    }

    @Test
    void PAN01_requiresAnExplicitChoiceAndKeepsOneEpisodeAcrossRequestsAndOrders()
            throws Exception {
        withSite(f -> {
            String first = f.request(f.machine, true);
            assertProblem(f.accept(first, REASON), 400, "INVALID_REQUEST");
            assertProblem(
                    f.accept(first, OPEN.replace("09:00:00", "08:00:00")), 400, "INVALID_REQUEST");
            var accepted =
                    f.accept(
                            first,
                            OPEN.replace("09:00:00", "08:00:00")
                                    .replace("}", ",\"startReason\":\"Heure confirmée\"}"));
            assertThat(accepted.statusCode()).isEqualTo(200);
            String episode = JsonPath.read(accepted.body(), "$.failureEpisodeId");
            assertThat(JsonPath.<String>read(accepted.body(), "$.stoppedAt")).isEqualTo(START);
            String second = f.request(f.machine, false);
            assertProblem(f.accept(second, OPEN), 400, "INVALID_REQUEST");
            assertThat(
                            JsonPath.<String>read(
                                    f.accept(second, f.join(episode)).body(), "$.failureEpisodeId"))
                    .isEqualTo(episode);
            String other = f.request(f.other, true);
            assertProblem(
                    f.accept(other, f.join(episode)), 400, "FAILURE_EPISODE_EQUIPMENT_MISMATCH");
            var own = f.call("GET", "intervention-requests/" + first, f.operator, null);
            assertThat(own.body()).doesNotContain("failureEpisodeId");
            for (String id : List.of(first, second, f.request(f.machine, false))) {
                if (!id.equals(first) && !id.equals(second))
                    assertThat(f.accept(id, REASON).statusCode()).isEqualTo(200);
                var order =
                        f.call(
                                "POST",
                                "work-orders",
                                f.manager,
                                """
                                {"requestId":"%s","equipmentId":"%s","kind":"CORRECTIVE","priority":"NORMAL",
                                 "dueAt":"2027-01-01T10:00:00Z"}
                                """
                                        .formatted(id, f.machine));
                assertThat(order.statusCode()).isEqualTo(201);
                assertThat(JsonPath.<String>read(order.body(), "$.requestId")).isEqualTo(id);
            }
            assertThat(
                            f.jdbc.queryForObject(
                                    """
                                    SELECT count(*) FROM siyana.work_orders o JOIN siyana.intervention_requests r ON r.id=o.request_id
                                    WHERE r.failure_episode_id = ?
                                    """,
                                    Integer.class,
                                    UUID.fromString(episode)))
                    .isEqualTo(2);
            assertThat(
                            f.jdbc.queryForObject(
                                    """
                                    SELECT details->>'startReason' FROM siyana.audit_events
                                    WHERE action = 'FAILURE_EPISODE_STARTED' AND resource_id = ?
                                    """,
                                    String.class,
                                    UUID.fromString(episode)))
                    .isEqualTo("Heure confirmée");
        });
    }

    @Test
    void PAN01_concurrentOpeningsLeaveOneDecisionAndAllowLateJoining() throws Exception {
        withSite(f -> {
            String first = f.request(f.machine, true);
            String second = f.request(f.machine, true);
            var start = new CountDownLatch(1);
            try (var pool = Executors.newFixedThreadPool(2)) {
                var a =
                        pool.submit(() -> {
                            start.await();
                            return f.accept(first, OPEN);
                        });
                var b =
                        pool.submit(() -> {
                            start.await();
                            return f.accept(second, OPEN);
                        });
                start.countDown();
                var ra = a.get(20, TimeUnit.SECONDS);
                var rb = b.get(20, TimeUnit.SECONDS);
                assertThat(List.of(ra.statusCode(), rb.statusCode()))
                        .containsExactlyInAnyOrder(200, 409);
                var winner = ra.statusCode() == 200 ? ra : rb;
                assertProblem(
                        ra.statusCode() == 409 ? ra : rb, 409, "FAILURE_EPISODE_ALREADY_OPEN");
                String episode = JsonPath.read(winner.body(), "$.failureEpisodeId");
                f.jdbc.update(
                        "UPDATE siyana.failure_episodes SET restored_at=started_at, restored_by=validated_by WHERE id=?",
                        UUID.fromString(episode));
                assertThat(
                                f.accept(ra.statusCode() == 409 ? first : second, f.join(episode))
                                        .statusCode())
                        .isEqualTo(200);
                assertThat(
                                f.jdbc.queryForObject(
                                        "SELECT count(*) FROM siyana.failure_episodes",
                                        Integer.class))
                        .isEqualTo(1);
                assertThat(
                                f.jdbc.queryForObject(
                                        """
                                        SELECT count(*) FROM siyana.audit_events
                                        WHERE action='FAILURE_EPISODE_STARTED' AND resource_id=?
                                        """,
                                        Integer.class,
                                        UUID.fromString(episode)))
                        .isEqualTo(1);
            }
        });
    }

    @Test
    void PAN01_episodeReadsRequireTheRoleAndSite() throws Exception {
        withSite(f -> {
            String id = f.request(f.machine, true);
            var response = f.accept(id, OPEN);
            String episode = JsonPath.read(response.body(), "$.failureEpisodeId");
            String list = "failure-episodes?equipmentId=" + f.machine;
            var visible = f.call("GET", list, f.manager, null);
            assertThat(JsonPath.<List<String>>read(visible.body(), "$.items[*].id"))
                    .containsExactly(episode);
            assertThat(f.call("GET", "failure-episodes/" + episode, f.manager, null).statusCode())
                    .isEqualTo(200);
            assertProblem(f.call("GET", list, f.operator, null), 403, "ACCESS_DENIED");
            assertProblem(f.call("GET", list, f.outside, null), 404, "EQUIPMENT_NOT_FOUND");
            assertProblem(
                    f.call("GET", "failure-episodes/" + episode, f.outside, null),
                    404,
                    "FAILURE_EPISODE_NOT_FOUND");
        });
    }
}
