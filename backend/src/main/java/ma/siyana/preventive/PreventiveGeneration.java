package ma.siyana.preventive;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import ma.siyana.workorders.PreventiveWorkOrders;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@EnableScheduling
class PreventiveGeneration {
    private static final Logger LOG = LoggerFactory.getLogger(PreventiveGeneration.class);
    private static final int PAGE_SIZE = 100;
    private static final String MISSING_DATES =
            """
            SELECT CAST(:first AS date) + CAST(n * :frequency AS integer) AS due_date
            FROM generate_series(0, CAST(:lastIndex AS bigint)) AS series(n)
            WHERE NOT EXISTS (
                SELECT 1 FROM siyana.preventive_occurrences
                WHERE plan_id = :plan AND due_date = CAST(:first AS date) + CAST(n * :frequency AS integer)
            )
            """;

    private final JdbcClient jdbc;
    private final PreventiveWorkOrders orders;
    private final Clock clock;
    private final TransactionTemplate transactions;

    PreventiveGeneration(
            JdbcClient jdbc,
            PreventiveWorkOrders orders,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.orders = orders;
        this.clock = clock;
        transactions = new TransactionTemplate(transactionManager);
        transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transactions.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    private record Candidate(LocalDate due, UUID id) {}

    private record Plan(LocalDate nextDue, int frequency, UUID equipment, UUID site, UUID author) {}

    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    void run() {
        LocalDate today = PreventivePlans.siteDay(clock.instant());
        if (today.isAfter(PreventivePlans.LAST_DATE)) today = PreventivePlans.LAST_DATE;
        scan(today);
    }

    private void scan(LocalDate today) {
        Candidate after = new Candidate(null, null);
        List<Candidate> page;
        do {
            page = candidates(today, after);
            for (Candidate candidate : page) {
                try {
                    transactions.executeWithoutResult(status -> generate(candidate.id(), today));
                } catch (RuntimeException failure) {
                    LOG.warn(
                            "Preventive generation failed for plan {} ({})",
                            candidate.id(),
                            failure.getClass().getSimpleName());
                }
                after = candidate;
            }
        } while (page.size() == PAGE_SIZE);
    }

    private List<Candidate> candidates(LocalDate today, Candidate after) {
        return jdbc.sql(
                        """
                        SELECT next_due_date, id FROM siyana.preventive_plans
                        WHERE active AND next_due_date <= :today
                          AND (CAST(:afterDue AS date) IS NULL OR
                               (next_due_date, id) > (CAST(:afterDue AS date), CAST(:afterId AS uuid)))
                        ORDER BY next_due_date, id LIMIT :limit
                        """)
                .param("today", today)
                .param("afterDue", after.due())
                .param("afterId", after.id())
                .param("limit", PAGE_SIZE)
                .query((row, index) ->
                        new Candidate(
                                row.getObject(1, LocalDate.class), row.getObject(2, UUID.class)))
                .list();
    }

    private void generate(UUID id, LocalDate today) {
        var locked =
                jdbc.sql(
                                """
                                SELECT next_due_date, frequency_days, equipment_id, site_id, created_by
                                FROM siyana.preventive_plans
                                WHERE id = :id AND active AND next_due_date <= :today
                                FOR NO KEY UPDATE
                                """)
                        .param("id", id)
                        .param("today", today)
                        .query((row, index) ->
                                new Plan(
                                        row.getObject(1, LocalDate.class),
                                        row.getInt(2),
                                        row.getObject(3, UUID.class),
                                        row.getObject(4, UUID.class),
                                        row.getObject(5, UUID.class)))
                        .optional();
        if (locked.isEmpty()) return;
        Plan plan = locked.orElseThrow();
        long lastIndex = ChronoUnit.DAYS.between(plan.nextDue(), today) / plan.frequency();
        dates(MISSING_DATES + " ORDER BY due_date LIMIT 1", id, plan, lastIndex)
                .query((row, index) -> row.getObject(1, LocalDate.class))
                .optional()
                .ifPresent(oldest -> {
                    UUID order =
                            orders.lockOrCreate(
                                    id,
                                    plan.equipment(),
                                    plan.site(),
                                    plan.author(),
                                    PreventivePlans.deadline(oldest));
                    dates(
                                    """
                                    INSERT INTO siyana.preventive_occurrences (plan_id, work_order_id, due_date)
                                    SELECT :plan, :order, due_date FROM (
                                    """
                                            + MISSING_DATES
                                            + ") AS missing ORDER BY due_date",
                                    id,
                                    plan,
                                    lastIndex)
                            .param("order", order)
                            .update();
                });
        LocalDate next =
                PreventivePlans.firstDate(plan.nextDue(), plan.frequency(), today.plusDays(1));
        jdbc.sql(
                        """
                        UPDATE siyana.preventive_plans SET next_due_date = :next WHERE id = :id
                        """)
                .param("next", next)
                .param("id", id)
                .update();
    }

    private JdbcClient.StatementSpec dates(String sql, UUID id, Plan plan, long lastIndex) {
        return jdbc.sql(sql)
                .param("plan", id)
                .param("first", plan.nextDue())
                .param("frequency", plan.frequency())
                .param("lastIndex", lastIndex);
    }
}
