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
import static org.awaitility.Awaitility.await;

import com.jayway.jsonpath.JsonPath;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import ma.siyana.assets.SiteIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

class InterventionRequestIntegrationTest {
    private static final String SYMPTOM = "Arrêt répété du tapis";

    @Test
    void INT01_requestersSubmitCompleteRequestsAndIncompleteOnesAreRefused() throws Exception {
        run((jdbc, http, api) -> {
            UUID site = site(jdbc, "CAS");
            UUID machine = equipment(jdbc, site, line(jdbc, site, "CAS-L1"));
            UUID operator = account(jdbc, "operator@example.invalid", "OPERATOR");
            UUID technician = account(jdbc, "technician@example.invalid", "TECHNICIAN");
            UUID manager = account(jdbc, "manager@example.invalid", "MAINTENANCE_MANAGER");
            UUID storekeeper =
                    account(
                            jdbc,
                            "storekeeper.operator@example.invalid",
                            "STOREKEEPER",
                            "OPERATOR");
            for (UUID requester : List.of(operator, technician, manager, storekeeper)) {
                assign(jdbc, requester, site);
            }
            String requests = api + "intervention-requests";

            Instant before = Instant.now().truncatedTo(ChronoUnit.MICROS);
            String operatorToken = login(http, api, "operator@example.invalid");
            var stopped =
                    send(
                            http,
                            "POST",
                            requests,
                            operatorToken,
                            body(machine, "  " + SYMPTOM + " ", "HIGH", "2026-12-25T07:45:00.5Z"));
            Instant after = Instant.now();
            assertThat(stopped.statusCode()).isEqualTo(201);
            String id = JsonPath.read(stopped.body(), "$.id");
            assertThat(JsonPath.<String>read(stopped.body(), "$.siteId"))
                    .isEqualTo(site.toString());
            assertThat(JsonPath.<String>read(stopped.body(), "$.equipmentId"))
                    .isEqualTo(machine.toString());
            assertThat(JsonPath.<String>read(stopped.body(), "$.symptom")).isEqualTo(SYMPTOM);
            assertThat(JsonPath.<String>read(stopped.body(), "$.severity")).isEqualTo("HIGH");
            assertThat(JsonPath.<Boolean>read(stopped.body(), "$.machineStopped")).isTrue();
            assertThat(JsonPath.<String>read(stopped.body(), "$.stoppedAt"))
                    .isEqualTo("2026-12-25T07:45:00.5Z");
            assertThat(JsonPath.<String>read(stopped.body(), "$.status")).isEqualTo("SUBMITTED");
            assertThat(JsonPath.<String>read(stopped.body(), "$.requestedBy"))
                    .isEqualTo(operator.toString());
            assertThat(Instant.parse(JsonPath.read(stopped.body(), "$.requestedAt")))
                    .isBetween(before, after);
            for (String decision : List.of("$.decidedBy", "$.decidedAt", "$.decisionReason")) {
                assertThat(JsonPath.<Object>read(stopped.body(), decision)).isNull();
            }
            assertThat(JsonPath.<Integer>read(stopped.body(), "$.version")).isZero();
            assertThat(send(http, "GET", requests + "/" + id, operatorToken, null).body())
                    .isEqualTo(stopped.body());

            // Every requester role submits, a cumulated one included, at each severity.
            var tokens =
                    List.of(
                            login(http, api, "technician@example.invalid"),
                            login(http, api, "manager@example.invalid"),
                            login(http, api, "storekeeper.operator@example.invalid"),
                            operatorToken);
            var severities = List.of("LOW", "NORMAL", "CRITICAL", "HIGH");
            for (int index = 0; index < tokens.size(); index++) {
                var running =
                        send(
                                http,
                                "POST",
                                requests,
                                tokens.get(index),
                                body(machine, SYMPTOM, severities.get(index), null));
                assertThat(running.statusCode()).isEqualTo(201);
                assertThat(JsonPath.<String>read(running.body(), "$.severity"))
                        .isEqualTo(severities.get(index));
                assertThat(JsonPath.<Boolean>read(running.body(), "$.machineStopped")).isFalse();
                assertThat(JsonPath.<Object>read(running.body(), "$.stoppedAt")).isNull();
            }
            assertThat(count(jdbc)).isEqualTo(5);

            String valid = body(machine, SYMPTOM, "HIGH", "2026-12-25T07:45:00Z");
            String running = body(machine, SYMPTOM, "HIGH", null);
            for (String invalid :
                    List.of(
                            "",
                            "{",
                            "[]",
                            "null",
                            "{}",
                            valid.replace("\"symptom\":\"" + SYMPTOM + "\",", ""),
                            valid.replace(SYMPTOM, "   "),
                            valid.replace(SYMPTOM, ""),
                            valid.replace("\"" + SYMPTOM + "\"", "null"),
                            valid.replace(SYMPTOM, "a".repeat(1001)),
                            valid.replace(SYMPTOM, "Arrêt\\nrépété"),
                            valid.replace("\"severity\":\"HIGH\",", ""),
                            valid.replace("HIGH", "URGENT"),
                            valid.replace("HIGH", "high"),
                            valid.replace("\"HIGH\"", "null"),
                            valid.replace("\"machineStopped\":true,", ""),
                            valid.replace("\"machineStopped\":true", "\"machineStopped\":\"true\""),
                            valid.replace("\"machineStopped\":true", "\"machineStopped\":null"),
                            valid.replace("\"2026-12-25T07:45:00Z\"", "null"),
                            valid.replace(",\"stoppedAt\":\"2026-12-25T07:45:00Z\"", ""),
                            valid.replace("07:45:00Z", "07:45:00+01:00"),
                            valid.replace("2026-12-25T07:45:00Z", "2026-12-25"),
                            valid.replace("07:45:00Z", "07:45:00.1234567Z"),
                            running.replace("null}", "\"2026-12-25T07:45:00Z\"}"),
                            running.replace(",\"stoppedAt\":null", ""),
                            valid.replace(machine.toString(), "not-a-uuid"),
                            valid.replace("\"" + machine + "\"", "null"),
                            valid.replace("{\"equipmentId\":\"" + machine + "\",", "{"),
                            valid.replace("}", ",\"requestedBy\":\"" + technician + "\"}"),
                            valid.replace("}", ",\"status\":\"ACCEPTED\"}"),
                            valid.replace("}", ",\"photo\":null}"),
                            valid.replace("{", "{\"severity\":\"LOW\","))) {
                assertProblem(
                        send(http, "POST", requests, operatorToken, invalid),
                        400,
                        "INVALID_REQUEST");
            }
            assertProblem(
                    send(
                            http,
                            "POST",
                            requests,
                            operatorToken,
                            body(UUID.randomUUID(), SYMPTOM, "HIGH", null)),
                    404,
                    "EQUIPMENT_NOT_FOUND");
            assertThat(count(jdbc)).isEqualTo(5);

            // Each submission is audited with its author, without the free-text symptom.
            var events = events(jdbc);
            assertThat(events)
                    .extracting(event -> event.get("action"))
                    .containsOnly("REQUEST_SUBMITTED")
                    .hasSize(5);
            assertThat(events)
                    .extracting(event -> event.get("actor_id"))
                    .containsExactly(
                            operator.toString(),
                            technician.toString(),
                            manager.toString(),
                            storekeeper.toString(),
                            operator.toString());
            assertThat(JsonPath.<Map<String, Object>>read(events.getFirst().get("details"), "$"))
                    .isEqualTo(
                            Map.of(
                                    "status",
                                    "SUBMITTED",
                                    "siteId",
                                    site.toString(),
                                    "equipmentId",
                                    machine.toString(),
                                    "severity",
                                    "HIGH",
                                    "machineStopped",
                                    true));
            assertThat(workOrders(jdbc)).isZero();
        });
    }

    @Test
    void NFRSEC01_onlyRequesterRolesSubmitAndFollowRequests() throws Exception {
        run((jdbc, http, api) -> {
            UUID site = site(jdbc, "CAS");
            UUID machine = equipment(jdbc, site, line(jdbc, site, "CAS-L1"));
            UUID operator = account(jdbc, "operator@example.invalid", "OPERATOR");
            assign(jdbc, operator, site);
            for (String role : List.of("ADMIN", "STOREKEEPER", "MANAGEMENT")) {
                assign(
                        jdbc,
                        account(jdbc, role.toLowerCase(Locale.ROOT) + "@example.invalid", role),
                        site);
            }
            String requests = api + "intervention-requests";
            String valid = body(machine, SYMPTOM, "HIGH", null);
            var submitted =
                    send(
                            http,
                            "POST",
                            requests,
                            login(http, api, "operator@example.invalid"),
                            valid);
            String request = requests + "/" + JsonPath.read(submitted.body(), "$.id");

            assertProblem(send(http, "POST", requests, null, valid), 401, "SESSION_REJECTED");
            assertProblem(
                    send(http, "GET", requests + "/mine", null, null), 401, "SESSION_REJECTED");
            assertProblem(send(http, "GET", request, null, null), 401, "SESSION_REJECTED");
            // ADMIN and STOREKEEPER alone grant no submission; direction never submits.
            for (String role : List.of("ADMIN", "STOREKEEPER", "MANAGEMENT")) {
                String token = login(http, api, role.toLowerCase(Locale.ROOT) + "@example.invalid");
                assertProblem(send(http, "POST", requests, token, valid), 403, "ACCESS_DENIED");
                assertProblem(send(http, "POST", requests, token, "{"), 403, "ACCESS_DENIED");
                assertProblem(
                        send(http, "GET", requests + "/mine", token, null), 403, "ACCESS_DENIED");
                var denied = send(http, "GET", request, token, null);
                assertProblem(denied, 403, "ACCESS_DENIED");
                assertThat(denied.body()).doesNotContain(site.toString(), machine.toString());
                assertProblem(
                        send(http, "GET", requests + "/not-a-uuid", token, null),
                        403,
                        "ACCESS_DENIED");
            }
            assertThat(count(jdbc)).isEqualTo(1);
            assertThat(events(jdbc)).hasSize(1);
        });
    }

    @Test
    void INT02_managersAcceptOrRejectWithReasonAndOperatorsSeeTheDecision() throws Exception {
        run((jdbc, http, api) -> {
            UUID site = site(jdbc, "CAS");
            UUID machine = equipment(jdbc, site, line(jdbc, site, "CAS-L1"));
            UUID operator = account(jdbc, "operator@example.invalid", "OPERATOR");
            UUID other = account(jdbc, "other@example.invalid", "OPERATOR");
            UUID technician = account(jdbc, "technician@example.invalid", "TECHNICIAN");
            UUID manager = account(jdbc, "manager@example.invalid", "MAINTENANCE_MANAGER");
            UUID admin = account(jdbc, "admin@example.invalid", "ADMIN");
            for (UUID assigned : List.of(operator, other, technician, manager, admin)) {
                assign(jdbc, assigned, site);
            }
            String operatorToken = login(http, api, "operator@example.invalid");
            String otherToken = login(http, api, "other@example.invalid");
            String technicianToken = login(http, api, "technician@example.invalid");
            String managerToken = login(http, api, "manager@example.invalid");
            String adminToken = login(http, api, "admin@example.invalid");
            String requests = api + "intervention-requests";
            String first = submit(http, requests, operatorToken, machine);
            String second = submit(http, requests, operatorToken, machine);
            String foreign = submit(http, requests, otherToken, machine);

            var pending = send(http, "GET", requests + "?status=SUBMITTED", managerToken, null);
            assertThat(pending.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<List<String>>read(pending.body(), "$[*].id"))
                    .containsExactly(first, second, foreign);
            // A requester sees only their own DIs; another requester's is answered as unknown.
            assertThat(
                            JsonPath.<List<String>>read(
                                    send(http, "GET", requests + "/mine", operatorToken, null)
                                            .body(),
                                    "$[*].id"))
                    .containsExactlyInAnyOrder(first, second);
            var hidden = send(http, "GET", requests + "/" + foreign, operatorToken, null);
            assertProblem(hidden, 404, "REQUEST_NOT_FOUND");
            String unknown = UUID.randomUUID().toString();
            assertThat(hidden.body().replace(foreign, unknown))
                    .isEqualTo(
                            send(http, "GET", requests + "/" + unknown, operatorToken, null)
                                    .body());
            assertThat(send(http, "GET", requests + "/" + foreign, managerToken, null).statusCode())
                    .isEqualTo(200);

            // Only the manager decides, and a decision without a reason is refused.
            String reason = "{\"reason\":\" Doublon de la DI précédente \"}";
            for (String token : List.of(operatorToken, technicianToken, adminToken)) {
                for (String decision : List.of("/accept", "/reject")) {
                    assertProblem(
                            send(http, "POST", requests + "/" + first + decision, token, reason),
                            403,
                            "ACCESS_DENIED");
                }
                assertProblem(
                        send(http, "GET", requests + "?status=SUBMITTED", token, null),
                        403,
                        "ACCESS_DENIED");
            }
            for (String invalid :
                    List.of(
                            "",
                            "{}",
                            "{\"reason\":\"   \"}",
                            "{\"reason\":null}",
                            "{\"reason\":\"" + "a".repeat(1001) + "\"}",
                            "{\"reason\":\"ok\",\"decidedBy\":\"" + technician + "\"}")) {
                for (String decision : List.of("/accept", "/reject")) {
                    assertProblem(
                            send(
                                    http,
                                    "POST",
                                    requests + "/" + first + decision,
                                    managerToken,
                                    invalid),
                            400,
                            "INVALID_REQUEST");
                }
            }
            for (String query : List.of("", "?status=", "?status=submitted", "?status=NEW")) {
                assertProblem(
                        send(http, "GET", requests + query, managerToken, null),
                        400,
                        "INVALID_REQUEST");
            }
            assertThat(events(jdbc)).hasSize(3);

            Instant before = Instant.now().truncatedTo(ChronoUnit.MICROS);
            var rejected =
                    send(http, "POST", requests + "/" + first + "/reject", managerToken, reason);
            Instant after = Instant.now();
            assertThat(rejected.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<String>read(rejected.body(), "$.status")).isEqualTo("REJECTED");
            assertThat(JsonPath.<String>read(rejected.body(), "$.decidedBy"))
                    .isEqualTo(manager.toString());
            assertThat(JsonPath.<String>read(rejected.body(), "$.decisionReason"))
                    .isEqualTo("Doublon de la DI précédente");
            assertThat(Instant.parse(JsonPath.read(rejected.body(), "$.decidedAt")))
                    .isBetween(before, after);
            assertThat(JsonPath.<Integer>read(rejected.body(), "$.version")).isEqualTo(1);
            var accepted =
                    send(
                            http,
                            "POST",
                            requests + "/" + second + "/accept",
                            managerToken,
                            "{\"reason\":\"Arrêt confirmé par le chef d’équipe\"}");
            assertThat(accepted.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<String>read(accepted.body(), "$.status")).isEqualTo("ACCEPTED");
            assertThat(JsonPath.<String>read(accepted.body(), "$.decisionReason"))
                    .isEqualTo("Arrêt confirmé par le chef d’équipe");

            // The operator finds the state, the decision, its author and its reason (R01).
            var mine = send(http, "GET", requests + "/mine", operatorToken, null);
            assertThat(JsonPath.<List<String>>read(mine.body(), "$[*].id"))
                    .containsExactlyInAnyOrder(first, second);
            assertThat(send(http, "GET", requests + "/" + first, operatorToken, null).body())
                    .isEqualTo(rejected.body());
            assertThat(send(http, "GET", requests + "/" + second, operatorToken, null).body())
                    .isEqualTo(accepted.body());
            assertThat(mine.body()).contains(rejected.body(), accepted.body());

            // A decided DI is never decided again.
            for (String id : List.of(first, second)) {
                for (String decision : List.of("/accept", "/reject")) {
                    assertProblem(
                            send(
                                    http,
                                    "POST",
                                    requests + "/" + id + decision,
                                    managerToken,
                                    reason),
                            409,
                            "REQUEST_ALREADY_DECIDED");
                }
            }
            assertThat(send(http, "GET", requests + "/" + first, managerToken, null).body())
                    .isEqualTo(rejected.body());
            assertThat(
                            JsonPath.<List<String>>read(
                                    send(
                                                    http,
                                                    "GET",
                                                    requests + "?status=REJECTED",
                                                    managerToken,
                                                    null)
                                            .body(),
                                    "$[*].id"))
                    .containsExactly(first);
            assertThat(
                            JsonPath.<List<String>>read(
                                    send(
                                                    http,
                                                    "GET",
                                                    requests + "?status=SUBMITTED",
                                                    managerToken,
                                                    null)
                                            .body(),
                                    "$[*].id"))
                    .containsExactly(foreign);

            var events = events(jdbc);
            assertThat(events)
                    .extracting(event -> event.get("action"))
                    .containsExactly(
                            "REQUEST_SUBMITTED",
                            "REQUEST_SUBMITTED",
                            "REQUEST_SUBMITTED",
                            "REQUEST_REJECTED",
                            "REQUEST_ACCEPTED");
            assertThat(events.subList(3, 5))
                    .extracting(event -> event.get("actor_id"))
                    .containsOnly(manager.toString());
            assertThat(JsonPath.<Map<String, Object>>read(events.get(3).get("details"), "$"))
                    .isEqualTo(
                            Map.of("status", "REJECTED", "reason", "Doublon de la DI précédente"));
            // Accepting creates no OT: OT creation from a DI is a later slice.
            assertThat(workOrders(jdbc)).isZero();
        });
    }

    @Test
    void INT02_concurrentDecisionsLetExactlyOneWin() throws Exception {
        run((jdbc, http, api) -> {
            UUID site = site(jdbc, "CAS");
            UUID machine = equipment(jdbc, site, line(jdbc, site, "CAS-L1"));
            UUID operator = account(jdbc, "operator@example.invalid", "OPERATOR");
            UUID manager = account(jdbc, "manager@example.invalid", "MAINTENANCE_MANAGER");
            UUID deputy = account(jdbc, "deputy@example.invalid", "MAINTENANCE_MANAGER");
            for (UUID assigned : List.of(operator, manager, deputy)) {
                assign(jdbc, assigned, site);
            }
            String requests = api + "intervention-requests";
            String id =
                    submit(http, requests, login(http, api, "operator@example.invalid"), machine);
            String managerToken = login(http, api, "manager@example.invalid");
            String deputyToken = login(http, api, "deputy@example.invalid");

            // Both decisions wait on a row lock held open, then race once it is released.
            List<HttpResponse<String>> responses;
            try (var pool = Executors.newFixedThreadPool(2);
                    var connection = jdbc.getDataSource().getConnection()) {
                connection.setAutoCommit(false);
                try (var lock =
                        connection.prepareStatement(
                                "SELECT id FROM siyana.intervention_requests WHERE id = ? FOR UPDATE")) {
                    lock.setObject(1, UUID.fromString(id));
                    lock.executeQuery().close();
                }
                var accept =
                        async(
                                pool,
                                () ->
                                        send(
                                                http,
                                                "POST",
                                                requests + "/" + id + "/accept",
                                                managerToken,
                                                "{\"reason\":\"Arrêt confirmé\"}"));
                var reject =
                        async(
                                pool,
                                () ->
                                        send(
                                                http,
                                                "POST",
                                                requests + "/" + id + "/reject",
                                                deputyToken,
                                                "{\"reason\":\"Doublon\"}"));
                await().atMost(Duration.ofSeconds(30))
                        .until(() ->
                                jdbc.queryForObject(
                                                """
                                                SELECT count(*) FROM pg_stat_activity
                                                WHERE datname = current_database()
                                                  AND wait_event_type = 'Lock'
                                                """,
                                                Integer.class)
                                        >= 2);
                connection.commit();
                responses =
                        List.of(accept.get(30, TimeUnit.SECONDS), reject.get(30, TimeUnit.SECONDS));
            }
            assertThat(responses)
                    .extracting(HttpResponse::statusCode)
                    .containsExactlyInAnyOrder(200, 409);
            var winner =
                    responses.stream()
                            .filter(response -> response.statusCode() == 200)
                            .findFirst()
                            .orElseThrow();
            assertThat(send(http, "GET", requests + "/" + id, managerToken, null).body())
                    .isEqualTo(winner.body());
            assertThat(JsonPath.<Integer>read(winner.body(), "$.version")).isEqualTo(1);
            assertThat(events(jdbc))
                    .extracting(event -> event.get("action"))
                    .containsExactly(
                            "REQUEST_SUBMITTED",
                            "REQUEST_" + JsonPath.<String>read(winner.body(), "$.status"));
        });
    }

    @Test
    void SOC02_requestsOfAnotherSiteAreAnsweredAsUnknown() throws Exception {
        run((jdbc, http, api) -> {
            UUID casablanca = site(jdbc, "CAS");
            UUID rabat = site(jdbc, "RAB");
            UUID machine = equipment(jdbc, casablanca, line(jdbc, casablanca, "CAS-L1"));
            UUID operator = account(jdbc, "operator@example.invalid", "OPERATOR");
            UUID manager = account(jdbc, "cas.manager@example.invalid", "MAINTENANCE_MANAGER");
            UUID rabatManager = account(jdbc, "rab.manager@example.invalid", "MAINTENANCE_MANAGER");
            assign(jdbc, operator, casablanca);
            assign(jdbc, manager, casablanca);
            assign(jdbc, rabatManager, rabat);
            String operatorToken = login(http, api, "operator@example.invalid");
            String managerToken = login(http, api, "cas.manager@example.invalid");
            String rabatToken = login(http, api, "rab.manager@example.invalid");
            String requests = api + "intervention-requests";
            String id = submit(http, requests, operatorToken, machine);
            String request = requests + "/" + id;
            String reason = "{\"reason\":\"Doublon\"}";
            String unknownId = UUID.randomUUID().toString();
            var unknown = send(http, "GET", requests + "/" + unknownId, rabatToken, null);
            assertProblem(unknown, 404, "REQUEST_NOT_FOUND");

            // Another site's DI and an unknown id get the same answer, apart from the echoed path.
            var hidden = send(http, "GET", request, rabatToken, null);
            assertThat(hidden.body().replace(id, unknownId)).isEqualTo(unknown.body());
            for (String decision : List.of("/accept", "/reject")) {
                var refused = send(http, "POST", request + decision, rabatToken, reason);
                assertThat(refused.body().replace(id, unknownId))
                        .isEqualTo(
                                send(
                                                http,
                                                "POST",
                                                requests + "/" + unknownId + decision,
                                                rabatToken,
                                                reason)
                                        .body());
                assertProblem(refused, 404, "REQUEST_NOT_FOUND");
            }
            assertThat(send(http, "GET", requests + "?status=SUBMITTED", rabatToken, null).body())
                    .isEqualTo("[]");
            String onCasablanca = body(machine, SYMPTOM, "HIGH", null);
            var foreignMachine = send(http, "POST", requests, rabatToken, onCasablanca);
            assertProblem(foreignMachine, 404, "EQUIPMENT_NOT_FOUND");
            assertThat(foreignMachine.body())
                    .isEqualTo(
                            send(
                                            http,
                                            "POST",
                                            requests,
                                            rabatToken,
                                            body(UUID.randomUUID(), SYMPTOM, "HIGH", null))
                                    .body());

            // Assignments are read on every request, so a removal applies to the open session.
            unassign(jdbc, operator, casablanca);
            assertThat(send(http, "GET", requests + "/mine", operatorToken, null).body())
                    .isEqualTo("[]");
            assertProblem(
                    send(http, "GET", request, operatorToken, null), 404, "REQUEST_NOT_FOUND");
            assertProblem(
                    send(http, "POST", requests, operatorToken, onCasablanca),
                    404,
                    "EQUIPMENT_NOT_FOUND");
            unassign(jdbc, manager, casablanca);
            assertProblem(
                    send(http, "POST", request + "/accept", managerToken, reason),
                    404,
                    "REQUEST_NOT_FOUND");
            assign(jdbc, operator, casablanca);
            assign(jdbc, manager, casablanca);
            assertThat(
                            JsonPath.<List<String>>read(
                                    send(http, "GET", requests + "/mine", operatorToken, null)
                                            .body(),
                                    "$[*].id"))
                    .containsExactly(id);

            // A submission or decision that meets an uncommitted site removal waits, then is
            // refused.
            assertProblem(
                    sendDuringSiteRemoval(
                            jdbc,
                            operator,
                            casablanca,
                            () -> send(http, "POST", requests, operatorToken, onCasablanca)),
                    404,
                    "EQUIPMENT_NOT_FOUND");
            assertProblem(
                    sendDuringSiteRemoval(
                            jdbc,
                            manager,
                            casablanca,
                            () -> send(http, "POST", request + "/accept", managerToken, reason)),
                    404,
                    "REQUEST_NOT_FOUND");
            assertThat(count(jdbc)).isEqualTo(1);
            assertThat(events(jdbc)).hasSize(1);
            assertThat(
                            jdbc.queryForObject(
                                    "SELECT status FROM siyana.intervention_requests",
                                    String.class))
                    .isEqualTo("SUBMITTED");
        });
    }

    @Test
    void INT01_databaseKeepsTheStopAndTheDecisionConsistent() throws Exception {
        run((jdbc, http, api) -> {
            UUID site = site(jdbc, "CAS");
            UUID machine = equipment(jdbc, site, line(jdbc, site, "CAS-L1"));
            UUID operator = account(jdbc, "operator@example.invalid", "OPERATOR");
            String insert =
                    """
                    INSERT INTO siyana.intervention_requests
                        (id, site_id, equipment_id, symptom, severity, machine_stopped, stopped_at,
                         status, requested_by, requested_at, decided_by, decided_at, decision_reason)
                    VALUES (gen_random_uuid(), '%s', '%s', 'Fuite', 'LOW', %s, %s, '%s', '%s', now(),
                            %s, %s, %s)
                    """;
            String by = "'" + operator + "'";
            for (String[] invalid :
                    List.of(
                            new String[] {"true", "NULL", "SUBMITTED", "NULL", "NULL", "NULL"},
                            new String[] {"false", "now()", "SUBMITTED", "NULL", "NULL", "NULL"},
                            new String[] {"false", "NULL", "REJECTED", by, "now()", "NULL"},
                            new String[] {"false", "NULL", "ACCEPTED", "NULL", "now()", "'Ok'"},
                            new String[] {"false", "NULL", "SUBMITTED", by, "now()", "'Ok'"},
                            new String[] {"false", "NULL", "CLOSED", by, "now()", "'Ok'"})) {
                String sql =
                        insert.formatted(
                                site,
                                machine,
                                invalid[0],
                                invalid[1],
                                invalid[2],
                                operator,
                                invalid[3],
                                invalid[4],
                                invalid[5]);
                assertThatThrownBy(() -> jdbc.execute(sql))
                        .isInstanceOf(DataIntegrityViolationException.class);
            }
            UUID rabat = site(jdbc, "RAB");
            assertThatThrownBy(() ->
                            jdbc.execute(
                                    insert.formatted(
                                            rabat,
                                            machine,
                                            "false",
                                            "NULL",
                                            "SUBMITTED",
                                            operator,
                                            "NULL",
                                            "NULL",
                                            "NULL")))
                    .isInstanceOf(DataIntegrityViolationException.class);
            jdbc.execute(
                    insert.formatted(
                            site,
                            machine,
                            "false",
                            "NULL",
                            "REJECTED",
                            operator,
                            by,
                            "now()",
                            "'Doublon'"));
            assertThat(count(jdbc)).isEqualTo(1);
        });
    }

    private static String body(UUID equipment, String symptom, String severity, String stoppedAt) {
        return ("{\"equipmentId\":\"%s\",\"symptom\":\"%s\",\"severity\":\"%s\","
                        + "\"machineStopped\":%s,\"stoppedAt\":%s}")
                .formatted(
                        equipment,
                        symptom,
                        severity,
                        stoppedAt != null,
                        stoppedAt == null ? "null" : "\"" + stoppedAt + "\"");
    }

    private static String submit(HttpClient http, String requests, String token, UUID machine)
            throws Exception {
        var submitted = send(http, "POST", requests, token, body(machine, SYMPTOM, "HIGH", null));
        assertThat(submitted.statusCode()).isEqualTo(201);
        return JsonPath.read(submitted.body(), "$.id");
    }

    private static CompletableFuture<HttpResponse<String>> async(
            Executor pool, SiteIntegrationTest.Request request) {
        return CompletableFuture.supplyAsync(
                () -> {
                    try {
                        return request.send();
                    } catch (Exception failure) {
                        throw new CompletionException(failure);
                    }
                },
                pool);
    }

    private static List<Map<String, String>> events(JdbcTemplate jdbc) {
        return jdbc.query(
                """
                SELECT actor_id, action, CAST(details AS text) AS details
                FROM siyana.audit_events WHERE resource_type = 'INTERVENTION_REQUEST' ORDER BY id
                """,
                (row, index) ->
                        Map.of(
                                "actor_id", row.getString("actor_id"),
                                "action", row.getString("action"),
                                "details", row.getString("details")));
    }

    private static int count(JdbcTemplate jdbc) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM siyana.intervention_requests", Integer.class);
    }

    private static int workOrders(JdbcTemplate jdbc) {
        return jdbc.queryForObject("SELECT count(*) FROM siyana.work_orders", Integer.class);
    }
}
