package ma.siyana.workorders;

import java.util.List;
import java.util.UUID;
import ma.siyana.identity.Accounts;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.SqlArrayValue;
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

    /**
     * Reads the technician's report scope in the caller's sync snapshot, limited to the OTs planned
     * or started when {@code activeOnly} is set.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<UUID> visibleOrderIds(UUID technician, boolean activeOnly) {
        var sites = accounts.sites(technician);
        if (sites.isEmpty()) return List.of();
        return jdbc.sql(
                        """
                        SELECT id FROM siyana.work_orders
                        WHERE assignee_id = :technician AND site_id = ANY(:sites)
                          AND (NOT :activeOnly
                               OR status IN ('PLANNED', 'IN_PROGRESS', 'WAITING_PART'))
                        """)
                .param("technician", technician)
                .param("sites", new SqlArrayValue("uuid", sites.toArray()))
                .param("activeOnly", activeOnly)
                .query(UUID.class)
                .list();
    }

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
