package ma.siyana.workorders;

import java.util.UUID;
import ma.siyana.identity.Accounts;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class WorkOrderReportAccess {
    private final JdbcClient jdbc;
    private final Accounts accounts;

    WorkOrderReportAccess(JdbcClient jdbc, Accounts accounts) {
        this.jdbc = jdbc;
        this.accounts = accounts;
    }

    private record AssignedOrder(UUID site, String status) {}

    /** Holds the OT and site assignment stable until the report transaction ends. */
    @Transactional(propagation = Propagation.MANDATORY)
    public String lockAssignedStatus(UUID technician, UUID order) {
        return jdbc.sql(
                        """
                        SELECT site_id, status FROM siyana.work_orders
                        WHERE id = :order AND assignee_id = :technician FOR SHARE
                        """)
                .param("order", order)
                .param("technician", technician)
                .query((row, index) ->
                        new AssignedOrder(
                                row.getObject("site_id", UUID.class), row.getString("status")))
                .optional()
                .filter(assigned -> accounts.hasLockedSite(technician, assigned.site()))
                .map(AssignedOrder::status)
                .orElseThrow(() ->
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "WORK_ORDER_NOT_FOUND"));
    }
}
