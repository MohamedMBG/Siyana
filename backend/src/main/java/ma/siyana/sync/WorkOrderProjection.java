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
     * projection commit together. The equipment name is refreshed from the machine record; the
     * acknowledgement version stays unchanged.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void assign(UUID workOrder, UUID technician, UUID equipment) {
        jdbc.sql(
                        """
                        insert into siyana.sync_work_order (id, account_id, equipment_id, equipment_name)
                        select :order, :technician, e.id, e.name from siyana.equipment e
                        where e.id = :equipment
                        on conflict (id) do update
                            set account_id = excluded.account_id, equipment_id = excluded.equipment_id,
                                equipment_name = excluded.equipment_name
                        """)
                .param("order", workOrder)
                .param("technician", technician)
                .param("equipment", equipment)
                .update();
    }
}
