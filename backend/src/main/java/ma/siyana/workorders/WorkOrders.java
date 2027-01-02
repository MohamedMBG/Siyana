package ma.siyana.workorders;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import ma.siyana.identity.Accounts;
import ma.siyana.identity.AuditTrail;
import ma.siyana.identity.Role;
import ma.siyana.sync.WorkOrderProjection;
import ma.siyana.sync.WorkReports;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class WorkOrders {
    private final JdbcClient jdbc;
    private final Clock clock;
    private final AuditTrail audit;
    private final WorkOrderProjection projection;
    private final Accounts accounts;
    private final WorkReports workReports;

    WorkOrders(
            JdbcClient jdbc,
            Clock clock,
            AuditTrail audit,
            WorkOrderProjection projection,
            Accounts accounts,
            WorkReports workReports) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.audit = audit;
        this.projection = projection;
        this.accounts = accounts;
        this.workReports = workReports;
    }

    static final class NotFound extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    static final class EquipmentNotFound extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    static final class TechnicianNotFound extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    static final class RequestNotAccepted extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    static final class RequestEquipmentMismatch extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    /** A command refused on the current state of the OT, which the answer reports. */
    static final class Conflict extends RuntimeException {
        private static final long serialVersionUID = 1L;
        final String code;
        final Status status;
        final long version;

        Conflict(String code, WorkOrder current) {
            this.code = code;
            this.status = current.status();
            this.version = current.version();
        }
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

    /** States of CDC section 8 reachable at G3 (ADR-038). */
    enum Status {
        NEW,
        PLANNED,
        IN_PROGRESS,
        WAITING_PART,
        CANCELLED
    }

    /** Transitions after planning (INT-05, ADR-002, ADR-038). */
    enum Action {
        START(Role.TECHNICIAN, Status.IN_PROGRESS, "WORK_ORDER_STARTED", Status.PLANNED),
        WAIT_FOR_PART(
                Role.TECHNICIAN,
                Status.WAITING_PART,
                "WORK_ORDER_WAITING_PART",
                Status.IN_PROGRESS),
        RESUME(Role.TECHNICIAN, Status.IN_PROGRESS, "WORK_ORDER_RESUMED", Status.WAITING_PART),
        CANCEL(
                Role.MAINTENANCE_MANAGER,
                Status.CANCELLED,
                "WORK_ORDER_CANCELLED",
                Status.NEW,
                Status.PLANNED),
        INTERRUPT(
                Role.MAINTENANCE_MANAGER,
                Status.CANCELLED,
                "WORK_ORDER_INTERRUPTED",
                Status.IN_PROGRESS,
                Status.WAITING_PART);

        final Role role;
        final Status target;
        final String event;
        private final List<Status> sources;

        Action(Role role, Status target, String event, Status... sources) {
            this.role = role;
            this.target = target;
            this.event = event;
            this.sources = List.of(sources);
        }

        /** A cancellation or an interruption is a manager decision with a reason (ADR-002). */
        boolean needsReason() {
            return target == Status.CANCELLED;
        }
    }

    record WorkOrder(
            UUID id,
            UUID siteId,
            UUID equipmentId,
            UUID requestId,
            Kind kind,
            Priority priority,
            OffsetDateTime dueAt,
            Status status,
            UUID assigneeId,
            OffsetDateTime plannedAt,
            long version,
            UUID createdBy,
            OffsetDateTime createdAt) {}

    /**
     * Creates the OT on the machine's site if that site is assigned to the author. A machine that
     * does not exist and a machine of another site are refused alike, so the answer reveals nothing
     * about other sites. Locking the assignment row makes a concurrent site removal wait for this
     * insert, or refuses the insert once the removal has committed.
     *
     * <p>A {@code request} names the accepted DI the OT answers (INT-03, ADR-041); several OT may
     * answer the same DI. A DI outside the author's sites is answered like an unknown one.
     */
    @Transactional
    WorkOrder create(
            UUID author,
            UUID equipment,
            UUID request,
            Kind kind,
            Priority priority,
            OffsetDateTime dueAt) {
        if (request != null) {
            checkRequest(author, request, equipment);
        }
        return insert(author, null, equipment, request, null, kind, priority, dueAt)
                .orElseThrow(EquipmentNotFound::new);
    }

    UUID lockOrCreatePreventive(
            UUID plan, UUID equipment, UUID site, UUID author, OffsetDateTime dueAt) {
        return jdbc.sql(
                        """
                        SELECT id FROM siyana.work_orders
                        WHERE preventive_plan_id = :plan AND status NOT IN ('CANCELLED', 'CLOSED')
                        FOR NO KEY UPDATE
                        """)
                .param("plan", plan)
                .query(UUID.class)
                .optional()
                .orElseGet(() ->
                        insert(
                                        author,
                                        site,
                                        equipment,
                                        null,
                                        plan,
                                        Kind.PREVENTIVE,
                                        Priority.NORMAL,
                                        dueAt)
                                .orElseThrow()
                                .id());
    }

    private Optional<WorkOrder> insert(
            UUID author,
            UUID site,
            UUID equipment,
            UUID request,
            UUID plan,
            Kind kind,
            Priority priority,
            OffsetDateTime dueAt) {
        String siteSource =
                plan == null
                        ? """
                        SELECT e.site_id FROM siyana.equipment AS e
                        JOIN siyana.user_sites AS s ON s.site_id = e.site_id AND s.user_id = :author
                        WHERE e.id = :equipment FOR KEY SHARE OF s
                        """
                        : "SELECT CAST(:site AS uuid) AS site_id";
        return jdbc.sql(
                        """
                        INSERT INTO siyana.work_orders
                            (id, site_id, equipment_id, request_id, preventive_plan_id, kind, priority,
                             due_at, created_by, created_at)
                        SELECT :id, scope.site_id, :equipment, CAST(:request AS uuid),
                               CAST(:plan AS uuid), :kind, :priority, :due, :author, :created FROM (
                        """
                                + siteSource
                                + ") AS scope RETURNING *")
                .param("id", UUID.randomUUID())
                .param("site", site)
                .param("equipment", equipment)
                .param("request", request)
                .param("plan", plan)
                .param("kind", kind.name())
                .param("priority", priority.name())
                .param("due", dueAt)
                .param("author", author)
                .param(
                        "created",
                        clock.instant().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC))
                .query(WorkOrders::row)
                .optional();
    }

    /**
     * The DI must be accepted, a final state, and concern the OT's machine. The share lock keeps
     * the DI row in place until the insert commits.
     */
    private void checkRequest(UUID author, UUID request, UUID equipment) {
        record Found(String status, UUID equipmentId) {}
        Found found =
                jdbc.sql(
                                """
                                SELECT r.status, r.equipment_id
                                FROM siyana.intervention_requests AS r
                                JOIN siyana.user_sites AS s
                                    ON s.site_id = r.site_id AND s.user_id = :author
                                WHERE r.id = :request
                                FOR KEY SHARE OF r, s
                                """)
                        .param("author", author)
                        .param("request", request)
                        .query((row, index) ->
                                new Found(
                                        row.getString("status"),
                                        row.getObject("equipment_id", UUID.class)))
                        .optional()
                        .orElseThrow(InterventionRequests.NotFound::new);
        if (!InterventionRequests.Status.ACCEPTED.name().equals(found.status())) {
            throw new RequestNotAccepted();
        }
        if (!found.equipmentId().equals(equipment)) {
            throw new RequestEquipmentMismatch();
        }
    }

    /** OTs of the reader's sites in one state, the most urgent due date first. */
    List<WorkOrder> list(UUID reader, Status status) {
        return jdbc.sql(
                        """
                        SELECT o.* FROM siyana.work_orders AS o
                        JOIN siyana.user_sites AS s ON s.site_id = o.site_id AND s.user_id = :reader
                        WHERE o.status = :status
                        ORDER BY o.due_at, o.id
                        """)
                .param("reader", reader)
                .param("status", status.name())
                .query(WorkOrders::row)
                .list();
    }

    record Technician(UUID id, String email) {}

    /**
     * The accounts {@link #assign} accepts for this OT, read in the snapshot of the scope check.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    List<Technician> technicians(UUID reader, UUID id) {
        return jdbc.sql(
                        """
                        SELECT u.id, u.email FROM siyana.users AS u
                        JOIN siyana.user_roles AS r ON r.user_id = u.id AND r.role = 'TECHNICIAN'
                        JOIN siyana.user_sites AS s ON s.user_id = u.id AND s.site_id = :site
                        WHERE u.enabled
                        ORDER BY u.email
                        """)
                .param("site", find(reader, id).siteId())
                .query((row, index) ->
                        new Technician(row.getObject("id", UUID.class), row.getString("email")))
                .list();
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

    /** The reports of an OT in the reader's sites, read in the snapshot of the access check. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    List<WorkReports.Report> reports(UUID reader, UUID id) {
        accounts.require(reader, Role.MAINTENANCE_MANAGER);
        find(reader, id);
        return workReports.list(id);
    }

    /**
     * Plans a new OT, or changes the technician or the date of a planned one (INT-04). The
     * technician must be an active account holding TECHNICIAN on the OT's site; any other account
     * is answered like an unknown one. The sync projection moves in the same transaction, so the
     * technician receives the OT at the next synchronisation and a former one no longer does.
     */
    @Transactional
    WorkOrder assign(
            UUID manager, UUID id, UUID technician, OffsetDateTime plannedAt, long version) {
        WorkOrder current = lock(id, manager, null);
        accounts.requireLocked(manager, Role.MAINTENANCE_MANAGER);
        check(
                current,
                version,
                current.status() == Status.NEW || current.status() == Status.PLANNED);
        // Locks keep a concurrent role or site removal from committing under the new assignment.
        jdbc.sql(
                        """
                        SELECT u.id FROM siyana.users AS u
                        JOIN siyana.user_roles AS r ON r.user_id = u.id AND r.role = 'TECHNICIAN'
                        JOIN siyana.user_sites AS s ON s.user_id = u.id AND s.site_id = :site
                        WHERE u.id = :technician AND u.enabled
                        FOR KEY SHARE OF r, s
                        """)
                .param("site", current.siteId())
                .param("technician", technician)
                .query(UUID.class)
                .optional()
                .orElseThrow(TechnicianNotFound::new);
        WorkOrder planned =
                jdbc.sql(
                                """
                                UPDATE siyana.work_orders
                                SET status = 'PLANNED', assignee_id = :technician,
                                    planned_at = :planned, version = version + 1
                                WHERE id = :id RETURNING *
                                """)
                        .param("technician", technician)
                        .param("planned", plannedAt)
                        .param("id", id)
                        .query(WorkOrders::row)
                        .single();
        projection.assign(id, technician, planned.equipmentId());
        audit.record(
                manager,
                current.status() == Status.NEW ? "WORK_ORDER_PLANNED" : "WORK_ORDER_REASSIGNED",
                "WORK_ORDER",
                id,
                Map.of(
                        "status", planned.status(),
                        "technicianId", technician,
                        "plannedAt", planned.plannedAt()));
        return planned;
    }

    /**
     * Applies a transition of CDC section 8 (INT-05). A technician acts only on an OT assigned to
     * them; another OT is answered like an unknown one.
     */
    @Transactional
    WorkOrder transition(UUID actor, UUID id, Action action, long version, String reason) {
        WorkOrder current = lock(id, actor, action.role == Role.TECHNICIAN ? actor : null);
        accounts.requireLocked(actor, action.role);
        check(current, version, action.sources.contains(current.status()));
        WorkOrder moved =
                jdbc.sql(
                                """
                                UPDATE siyana.work_orders SET status = :status, version = version + 1
                                WHERE id = :id RETURNING *
                                """)
                        .param("status", action.target.name())
                        .param("id", id)
                        .query(WorkOrders::row)
                        .single();
        audit.record(
                actor,
                action.event,
                "WORK_ORDER",
                id,
                reason == null
                        ? Map.of("status", moved.status())
                        : Map.of("status", moved.status(), "reason", reason));
        return moved;
    }

    /**
     * Locks the OT within the actor's sites, and assigned to {@code assignee} when given. A
     * concurrent command waits for this transaction and then sees the new version, so two commands
     * on the same version cannot both succeed; a concurrent site removal waits as well.
     */
    private WorkOrder lock(UUID id, UUID actor, UUID assignee) {
        return jdbc.sql(
                        """
                        SELECT o.* FROM siyana.work_orders AS o
                        JOIN siyana.user_sites AS s ON s.site_id = o.site_id AND s.user_id = :actor
                        WHERE o.id = :id
                          AND (CAST(:assignee AS uuid) IS NULL OR o.assignee_id = :assignee)
                        FOR NO KEY UPDATE OF o FOR KEY SHARE OF s
                        """)
                .param("id", id)
                .param("actor", actor)
                .param("assignee", assignee)
                .query(WorkOrders::row)
                .optional()
                .orElseThrow(NotFound::new);
    }

    /** No last-write-wins (CDC section 9.7): the command names the version it was decided on. */
    private static void check(WorkOrder current, long version, boolean allowed) {
        if (current.version() != version) {
            throw new Conflict("VERSION_CONFLICT", current);
        }
        if (!allowed) {
            throw new Conflict("TRANSITION_NOT_ALLOWED", current);
        }
    }

    private static WorkOrder row(ResultSet row, int index) throws SQLException {
        return new WorkOrder(
                row.getObject("id", UUID.class),
                row.getObject("site_id", UUID.class),
                row.getObject("equipment_id", UUID.class),
                row.getObject("request_id", UUID.class),
                Kind.valueOf(row.getString("kind")),
                Priority.valueOf(row.getString("priority")),
                row.getObject("due_at", OffsetDateTime.class),
                Status.valueOf(row.getString("status")),
                row.getObject("assignee_id", UUID.class),
                row.getObject("planned_at", OffsetDateTime.class),
                row.getLong("version"),
                row.getObject("created_by", UUID.class),
                row.getObject("created_at", OffsetDateTime.class));
    }
}
