package ma.siyana.workorders;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

@Service
class WorkOrders {
    private final JdbcClient jdbc;
    private final Clock clock;

    WorkOrders(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    static final class NotFound extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    static final class EquipmentNotFound extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    enum Kind {
        CORRECTIVE,
        PREVENTIVE
    }

    /** The four levels of ADR-033. */
    enum Priority {
        LOW,
        NORMAL,
        HIGH,
        CRITICAL
    }

    record WorkOrder(
            UUID id,
            UUID siteId,
            UUID equipmentId,
            Kind kind,
            Priority priority,
            OffsetDateTime dueAt,
            String status,
            long version,
            UUID createdBy,
            OffsetDateTime createdAt) {}

    /**
     * Creates the OT on the machine's site if that site is assigned to the author. A machine that
     * does not exist and a machine of another site are refused alike, so the answer reveals nothing
     * about other sites. Locking the assignment row makes a concurrent site removal wait for this
     * insert, or refuses the insert once the removal has committed.
     */
    WorkOrder create(
            UUID author, UUID equipment, Kind kind, Priority priority, OffsetDateTime dueAt) {
        return jdbc.sql(
                        """
                        INSERT INTO siyana.work_orders
                            (id, site_id, equipment_id, kind, priority, due_at, created_by, created_at)
                        SELECT :id, e.site_id, e.id, :kind, :priority, :due, :author, :created
                        FROM siyana.equipment AS e
                        JOIN siyana.user_sites AS s ON s.site_id = e.site_id AND s.user_id = :author
                        WHERE e.id = :equipment
                        FOR KEY SHARE OF s
                        RETURNING *
                        """)
                .param("id", UUID.randomUUID())
                .param("kind", kind.name())
                .param("priority", priority.name())
                .param("due", dueAt)
                .param("author", author)
                .param(
                        "created",
                        clock.instant().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC))
                .param("equipment", equipment)
                .query(WorkOrders::row)
                .optional()
                .orElseThrow(EquipmentNotFound::new);
    }

    /** An OT outside the reader's sites is answered like an unknown one. */
    WorkOrder find(UUID reader, UUID id) {
        return jdbc.sql(
                        """
                        SELECT o.* FROM siyana.work_orders AS o
                        WHERE o.id = :id AND EXISTS (
                            SELECT 1 FROM siyana.user_sites AS s
                            WHERE s.user_id = :reader AND s.site_id = o.site_id)
                        """)
                .param("id", id)
                .param("reader", reader)
                .query(WorkOrders::row)
                .optional()
                .orElseThrow(NotFound::new);
    }

    private static WorkOrder row(ResultSet row, int index) throws SQLException {
        return new WorkOrder(
                row.getObject("id", UUID.class),
                row.getObject("site_id", UUID.class),
                row.getObject("equipment_id", UUID.class),
                Kind.valueOf(row.getString("kind")),
                Priority.valueOf(row.getString("priority")),
                row.getObject("due_at", OffsetDateTime.class),
                row.getString("status"),
                row.getLong("version"),
                row.getObject("created_by", UUID.class),
                row.getObject("created_at", OffsetDateTime.class));
    }
}
