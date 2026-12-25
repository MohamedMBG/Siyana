package ma.siyana.sync;

import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Keeps the technician's sync projection of an OT in step with its assignment (INT-04). */
@Service
public class WorkOrderProjection {
    private final JdbcClient jdbc;

    WorkOrderProjection(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Gives the OT to {@code technician} in the caller's transaction, so the assignment and the
     * projection commit together. The acknowledgement version and an existing equipment name stay
     * unchanged. A new row gets an empty name: equipment records hold no name (ADR-038).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void assign(UUID workOrder, UUID technician, UUID equipment) {
        jdbc.sql(
                        """
                        insert into siyana.sync_work_order (id, account_id, equipment_id, equipment_name)
                        values (:order, :technician, :equipment, '')
                        on conflict (id) do update
                            set account_id = excluded.account_id, equipment_id = excluded.equipment_id
                        """)
                .param("order", workOrder)
                .param("technician", technician)
                .param("equipment", equipment)
                .update();
    }
}
