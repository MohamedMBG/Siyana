package ma.siyana.preventive;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import ma.siyana.identity.Accounts;
import ma.siyana.identity.Role;
import ma.siyana.workorders.PreventiveWorkOrders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class PreventiveOccurrences {
    private final JdbcClient jdbc;
    private final Accounts accounts;
    private final PreventiveWorkOrders orders;

    PreventiveOccurrences(JdbcClient jdbc, Accounts accounts, PreventiveWorkOrders orders) {
        this.jdbc = jdbc;
        this.accounts = accounts;
        this.orders = orders;
    }

    record Occurrence(UUID planId, LocalDate dueDate, UUID workOrderId) {}

    record Page(List<Occurrence> items, LocalDate nextAfter) {}

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    Page list(UUID reader, UUID order, LocalDate after, int limit) {
        accounts.require(reader, Role.MAINTENANCE_MANAGER);
        if (!orders.isVisible(reader, order)) {
            throw new PreventivePlans.Rejected("WORK_ORDER_NOT_FOUND");
        }
        var rows =
                jdbc.sql(
                                """
                                SELECT plan_id, due_date FROM siyana.preventive_occurrences
                                WHERE work_order_id = :order AND (CAST(:after AS date) IS NULL OR due_date > CAST(:after AS date))
                                ORDER BY due_date LIMIT :limit
                                """)
                        .param("order", order)
                        .param("after", after)
                        .param("limit", limit + 1)
                        .query((row, index) ->
                                new Occurrence(
                                        row.getObject(1, UUID.class),
                                        row.getObject(2, LocalDate.class),
                                        order))
                        .list();
        if (rows.size() <= limit) return new Page(rows, null);
        return new Page(List.copyOf(rows.subList(0, limit)), rows.get(limit - 1).dueDate());
    }
}
