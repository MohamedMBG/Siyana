package ma.siyana.preventive;

import static ma.siyana.assets.SiteIntegrationTest.account;
import static ma.siyana.assets.SiteIntegrationTest.assertProblem;
import static ma.siyana.assets.SiteIntegrationTest.assign;
import static ma.siyana.assets.SiteIntegrationTest.equipment;
import static ma.siyana.assets.SiteIntegrationTest.line;
import static ma.siyana.assets.SiteIntegrationTest.login;
import static ma.siyana.assets.SiteIntegrationTest.runWithContext;
import static ma.siyana.assets.SiteIntegrationTest.send;
import static ma.siyana.assets.SiteIntegrationTest.site;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.jayway.jsonpath.JsonPath;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import ma.siyana.assets.Machines;
import ma.siyana.identity.Accounts;
import ma.siyana.workorders.PreventiveWorkOrders;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class PreventiveGenerationTest {
    private static final LocalDate FIRST = LocalDate.of(2099, 1, 10);
    private static final ZoneId ZONE = ZoneId.of("Africa/Casablanca");

    private record Fixture(
            BeanFactory beans,
            JdbcTemplate jdbc,
            HttpClient http,
            String api,
            UUID machine,
            UUID manager,
            String token) {
        UUID plan(LocalDate anchor, int frequency) {
            Clock clock = clock(FIRST);
            var plans =
                    new PreventivePlans(
                            beans.getBean(JdbcClient.class),
                            clock,
                            beans.getBean(Accounts.class),
                            beans.getBean(Machines.class));
            return new TransactionTemplate(beans.getBean(PlatformTransactionManager.class))
                    .execute(status ->
                            plans.create(
                                            manager,
                                            machine,
                                            new PreventivePlans.Rule(frequency, anchor, List.of()))
                                    .plan()
                                    .id());
        }

        void run(LocalDate date) {
            new PreventiveGeneration(
                            beans.getBean(JdbcClient.class),
                            beans.getBean(PreventiveWorkOrders.class),
                            clock(date),
                            beans.getBean(PlatformTransactionManager.class))
                    .run();
        }

        List<LocalDate> dates(UUID plan) {
            return jdbc
                    .queryForList(
                            """
                            SELECT due_date FROM siyana.preventive_occurrences WHERE plan_id = ? ORDER BY due_date
                            """,
                            java.sql.Date.class,
                            plan)
                    .stream()
                    .map(java.sql.Date::toLocalDate)
                    .toList();
        }

        List<UUID> orders(UUID plan) {
            return jdbc.queryForList(
                    """
                    SELECT id FROM siyana.work_orders WHERE preventive_plan_id = ? ORDER BY due_at
                    """,
                    UUID.class,
                    plan);
        }

        HttpResponse<String> request(String method, String path, String bearer, String body)
                throws Exception {
            return send(http, method, api + path, bearer, body);
        }
    }

    private interface Scenario {
        void run(Fixture fixture) throws Exception;
    }

    private static void withPlanSite(Scenario scenario) throws Exception {
        runWithContext((context, jdbc, http, api) -> {
            UUID site = site(jdbc, "CAS");
            UUID machine = equipment(jdbc, site, line(jdbc, site, "CAS-1"));
            UUID manager = account(jdbc, "manager@example.invalid", "MAINTENANCE_MANAGER");
            assign(jdbc, manager, site);
            scenario.run(
                    new Fixture(
                            context,
                            jdbc,
                            http,
                            api,
                            machine,
                            manager,
                            login(http, api, "manager@example.invalid")));
        });
    }

    @Test
    void PRE04_calendarBoundaryAndCatchUp() throws Exception {
        withPlanSite(f -> {
            UUID plan = f.plan(FIRST, 2);
            f.run(FIRST.minusDays(1));
            assertThat(f.orders(plan)).isEmpty();
            f.run(FIRST.plusDays(4));
            assertThat(f.dates(plan)).containsExactly(FIRST, FIRST.plusDays(2), FIRST.plusDays(4));
            assertThat(f.orders(plan)).hasSize(1);
            assertThat(
                            f.jdbc.queryForObject(
                                    """
                                    SELECT count(*) FROM siyana.work_orders
                                    WHERE id = ? AND due_at = ? AND created_by = ? AND kind = 'PREVENTIVE'
                                      AND priority = 'NORMAL' AND status = 'NEW' AND version = 0
                                      AND request_id IS NULL AND assignee_id IS NULL AND planned_at IS NULL
                                    """,
                                    Integer.class,
                                    f.orders(plan).getFirst(),
                                    PreventivePlans.deadline(FIRST),
                                    f.manager))
                    .isEqualTo(1);
        });
    }

    @Test
    void PRE04_oldAnchorCatchesUpOnlySinceCreation() throws Exception {
        withPlanSite(f -> {
            UUID plan = f.plan(LocalDate.of(1, 1, 1), 1);
            f.run(FIRST.plusDays(2));
            f.run(FIRST.plusDays(2));
            assertThat(f.dates(plan)).containsExactly(FIRST, FIRST.plusDays(1), FIRST.plusDays(2));
            assertThat(f.orders(plan)).hasSize(1);
        });
    }

    @Test
    void PRE04_idempotentAndConcurrentRuns() throws Exception {
        withPlanSite(f -> {
            UUID plan = f.plan(FIRST, 1);
            var manual =
                    f.request(
                            "POST",
                            "work-orders",
                            f.token,
                            """
                            {"equipmentId":"%s","kind":"PREVENTIVE","priority":"NORMAL","dueAt":"2099-01-11T10:00:00Z"}
                            """
                                    .formatted(f.machine));
            assertThat(manual.statusCode()).isEqualTo(201);
            String manualId = JsonPath.read(manual.body(), "$.id");
            var empty =
                    f.request(
                            "GET", "preventive-occurrences?workOrderId=" + manualId, f.token, null);
            assertThat(empty.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<List<?>>read(empty.body(), "$.items")).isEmpty();
            blockedRuns(
                    f,
                    "UPDATE siyana.preventive_plans SET active = true WHERE id = ?",
                    plan,
                    2,
                    () -> f.run(FIRST));
            f.run(FIRST);
            assertThat(f.dates(plan)).containsExactly(FIRST);
            assertThat(f.orders(plan)).hasSize(1).doesNotContain(UUID.fromString(manualId));
        });
    }

    @Test
    void PRE04_reusesOpenOrderAndKeepsTerminalHistory() throws Exception {
        withPlanSite(f -> {
            UUID plan = f.plan(FIRST, 1);
            f.run(FIRST);
            UUID first = f.orders(plan).getFirst();
            f.run(FIRST.plusDays(1));
            assertThat(f.orders(plan)).containsExactly(first);
            assertThat(f.dates(plan)).containsExactly(FIRST, FIRST.plusDays(1));

            blockedRuns(
                    f,
                    "UPDATE siyana.work_orders SET status = 'CANCELLED' WHERE id = ?",
                    first,
                    1,
                    () -> f.run(FIRST.plusDays(2)));
            assertThat(f.orders(plan)).hasSize(2);
            var second = f.orders(plan).getLast();
            f.jdbc.update(
                    "UPDATE siyana.work_orders SET status = 'CANCELLED' WHERE id = ?", second);
            f.run(FIRST.plusDays(2));
            assertThat(f.orders(plan)).containsExactly(first, second);
            assertThat(
                            f.jdbc.queryForList(
                                    """
                                    SELECT due_date FROM siyana.preventive_occurrences WHERE work_order_id = ? ORDER BY due_date
                                    """,
                                    java.sql.Date.class,
                                    first))
                    .containsExactly(
                            java.sql.Date.valueOf(FIRST), java.sql.Date.valueOf(FIRST.plusDays(1)));
            assertThat(f.dates(plan)).containsExactly(FIRST, FIRST.plusDays(1), FIRST.plusDays(2));
        });
    }

    @Test
    void PRE04_resumesAfterRollback() throws Exception {
        withPlanSite(f -> {
            UUID broken = f.plan(FIRST, 1);
            UUID healthy = f.plan(FIRST, 1);
            for (LocalDate failedDate : List.of(FIRST, FIRST.plusDays(1))) {
                f.jdbc.execute(
                        """
                        ALTER TABLE siyana.preventive_occurrences ADD CONSTRAINT test_failure
                        CHECK (plan_id <> '%s' OR due_date <> DATE '%s')
                        """
                                .formatted(broken, failedDate));
                f.run(FIRST.plusDays(1));
                assertThat(f.orders(broken)).isEmpty();
                assertThat(f.dates(broken)).isEmpty();
                assertThat(f.orders(healthy)).hasSize(1);
                assertThat(f.dates(healthy)).hasSize(2);
                f.jdbc.execute(
                        "ALTER TABLE siyana.preventive_occurrences DROP CONSTRAINT test_failure");
            }
            f.run(FIRST.plusDays(1));
            assertThat(f.orders(broken)).hasSize(1);
            assertThat(f.dates(broken)).containsExactly(FIRST, FIRST.plusDays(1));
        });
    }

    @Test
    void PRE04_respectsEditAndDeactivation() throws Exception {
        withPlanSite(f -> {
            UUID plan = f.plan(FIRST, 1);
            f.run(FIRST);
            UUID oldOrder = f.orders(plan).getFirst();
            assertThat(
                            f.request(
                                            "PUT",
                                            "preventive-plans/" + plan,
                                            f.token,
                                            """
                                            {"version":0,"frequencyDays":2,"anchorDate":"%s","checklist":[]}
                                            """
                                                    .formatted(FIRST))
                                    .statusCode())
                    .isEqualTo(200);
            f.run(FIRST.plusDays(3));
            assertThat(f.orders(plan)).containsExactly(oldOrder);
            assertThat(f.dates(plan)).containsExactly(FIRST, FIRST.plusDays(2));
            blockedRuns(
                    f,
                    "UPDATE siyana.preventive_plans SET active = false WHERE id = ?",
                    plan,
                    1,
                    () -> f.run(FIRST.plusDays(4)));
            assertThat(f.dates(plan)).containsExactly(FIRST, FIRST.plusDays(2));
        });
    }

    @Test
    void PRE04_scopesOccurrenceReadAndEnforcesConstraints() throws Exception {
        withPlanSite(f -> {
            UUID plan = f.plan(FIRST, 1);
            UUID other = f.plan(FIRST, 2);
            f.run(FIRST.plusDays(2));
            UUID order = f.orders(plan).getFirst();
            String path = "preventive-occurrences?workOrderId=" + order;
            var page = f.request("GET", path + "&limit=1", f.token, null);
            assertThat(page.statusCode()).isEqualTo(200);
            assertThat(JsonPath.<List<String>>read(page.body(), "$.items[*].dueDate"))
                    .containsExactly(FIRST.toString());
            assertThat(JsonPath.<List<String>>read(page.body(), "$.items[*].planId"))
                    .containsExactly(plan.toString());
            var rest = f.request("GET", path + "&after=" + FIRST, f.token, null);
            assertThat(JsonPath.<List<String>>read(rest.body(), "$.items[*].dueDate"))
                    .containsExactly(FIRST.plusDays(1).toString(), FIRST.plusDays(2).toString());
            assertProblem(
                    f.request("GET", path + "&after=2099-02-29", f.token, null),
                    400,
                    "INVALID_REQUEST");
            assertProblem(f.request("GET", path, null, null), 401, "SESSION_REJECTED");
            account(f.jdbc, "operator@example.invalid", "OPERATOR");
            account(f.jdbc, "outside@example.invalid", "MAINTENANCE_MANAGER");
            assertProblem(
                    f.request("GET", path, login(f.http, f.api, "operator@example.invalid"), null),
                    403,
                    "ACCESS_DENIED");
            assertProblem(
                    f.request("GET", path, login(f.http, f.api, "outside@example.invalid"), null),
                    404,
                    "WORK_ORDER_NOT_FOUND");
            String insert = "INSERT INTO siyana.preventive_occurrences VALUES (?, ?, ?)";
            assertThatThrownBy(() -> f.jdbc.update(insert, plan, FIRST, order))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> f.jdbc.update(insert, other, FIRST.plusDays(3), order))
                    .isInstanceOf(DataIntegrityViolationException.class);
        });
    }

    private static Clock clock(LocalDate day) {
        return Clock.fixed(day.atTime(12, 0).atZone(ZONE).toInstant(), ZoneOffset.UTC);
    }

    private static void blockedRuns(Fixture f, String update, UUID id, int count, Runnable run)
            throws Exception {
        try (var pool = Executors.newFixedThreadPool(count);
                var connection =
                        java.util.Objects.requireNonNull(f.jdbc.getDataSource()).getConnection()) {
            connection.setAutoCommit(false);
            try (var statement = connection.prepareStatement(update)) {
                statement.setObject(1, id);
                assertThat(statement.executeUpdate()).isEqualTo(1);
            }
            var jobs =
                    java.util.stream.IntStream.range(0, count)
                            .mapToObj(index -> pool.submit(run))
                            .toList();
            await().atMost(Duration.ofSeconds(20))
                    .until(() ->
                            f.jdbc.queryForObject(
                                            """
                                            SELECT count(*) FROM pg_stat_activity
                                            WHERE datname = current_database() AND wait_event_type = 'Lock'
                                            """,
                                            Integer.class)
                                    >= count);
            connection.commit();
            for (var job : jobs) job.get(20, TimeUnit.SECONDS);
        }
    }
}
