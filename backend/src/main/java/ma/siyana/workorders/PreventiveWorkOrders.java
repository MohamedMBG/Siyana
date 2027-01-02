package ma.siyana.workorders;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class PreventiveWorkOrders {
    private final WorkOrders orders;

    PreventiveWorkOrders(WorkOrders orders) {
        this.orders = orders;
    }

    /** The caller holds the plan lock until the occurrence writes commit. */
    public UUID lockOrCreate(
            UUID plan, UUID equipment, UUID site, UUID author, OffsetDateTime dueAt) {
        return orders.lockOrCreatePreventive(plan, equipment, site, author, dueAt);
    }

    public boolean isVisible(UUID reader, UUID order) {
        try {
            orders.find(reader, order);
            return true;
        } catch (WorkOrders.NotFound hidden) {
            return false;
        }
    }
}
