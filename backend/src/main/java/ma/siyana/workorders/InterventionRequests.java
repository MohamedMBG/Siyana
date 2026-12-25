package ma.siyana.workorders;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.siyana.identity.AuditTrail;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** DI submission, follow-up and decision, within the caller's sites (INT-01, INT-02). */
@Service
class InterventionRequests {
    private static final String RESOURCE = "INTERVENTION_REQUEST";

    private final JdbcClient jdbc;
    private final Clock clock;
    private final AuditTrail audit;

    InterventionRequests(JdbcClient jdbc, Clock clock, AuditTrail audit) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.audit = audit;
    }

    static final class NotFound extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    static final class AlreadyDecided extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    /** Declared by the requester; it sets neither the OT priority nor a stop (ADR-037). */
    enum Severity {
        LOW,
        NORMAL,
        HIGH,
        CRITICAL
    }

    enum Status {
        SUBMITTED,
        ACCEPTED,
        REJECTED
    }

    record InterventionRequest(
            UUID id,
            UUID siteId,
            UUID equipmentId,
            String symptom,
            Severity severity,
            boolean machineStopped,
            OffsetDateTime stoppedAt,
            Status status,
            UUID requestedBy,
            OffsetDateTime requestedAt,
            UUID decidedBy,
            OffsetDateTime decidedAt,
            String decisionReason,
            long version) {}

    /**
     * Submits the DI on the machine's site if that site is assigned to the requester. An unknown
     * machine and a machine of another site are refused alike. Locking the assignment row orders
     * the insert with a concurrent site removal, as for an OT (ADR-033).
     */
    @Transactional
    InterventionRequest submit(
            UUID requester,
            UUID equipment,
            String symptom,
            Severity severity,
            OffsetDateTime stoppedAt) {
        InterventionRequest submitted =
                jdbc.sql(
                                """
                                INSERT INTO siyana.intervention_requests
                                    (id, site_id, equipment_id, symptom, severity, machine_stopped,
                                     stopped_at, requested_by, requested_at)
                                SELECT :id, e.site_id, e.id, :symptom, :severity, :stopped,
                                       CAST(:stoppedAt AS timestamptz), :requester, :now
                                FROM siyana.equipment AS e
                                JOIN siyana.user_sites AS s
                                    ON s.site_id = e.site_id AND s.user_id = :requester
                                WHERE e.id = :equipment
                                FOR KEY SHARE OF s
                                RETURNING *
                                """)
                        .param("id", UUID.randomUUID())
                        .param("symptom", symptom)
                        .param("severity", severity.name())
                        .param("stopped", stoppedAt != null)
                        .param("stoppedAt", stoppedAt)
                        .param("requester", requester)
                        .param("now", now())
                        .param("equipment", equipment)
                        .query(InterventionRequests::row)
                        .optional()
                        .orElseThrow(WorkOrders.EquipmentNotFound::new);
        audit.record(
                requester,
                "REQUEST_SUBMITTED",
                RESOURCE,
                submitted.id(),
                Map.of(
                        "status", submitted.status(),
                        "siteId", submitted.siteId(),
                        "equipmentId", submitted.equipmentId(),
                        "severity", submitted.severity(),
                        "machineStopped", submitted.machineStopped()));
        return submitted;
    }

    /** The requester's own DIs on their current sites, newest first. */
    List<InterventionRequest> mine(UUID requester) {
        return jdbc.sql(
                        """
                        SELECT r.* FROM siyana.intervention_requests AS r
                        JOIN siyana.user_sites AS s
                            ON s.site_id = r.site_id AND s.user_id = :requester
                        WHERE r.requested_by = :requester
                        ORDER BY r.requested_at DESC, r.id
                        """)
                .param("requester", requester)
                .query(InterventionRequests::row)
                .list();
    }

    /**
     * DIs of the reader's sites in one status, oldest first so pending ones are handled in order.
     */
    List<InterventionRequest> list(UUID reader, Status status) {
        return jdbc.sql(
                        """
                        SELECT r.* FROM siyana.intervention_requests AS r
                        JOIN siyana.user_sites AS s
                            ON s.site_id = r.site_id AND s.user_id = :reader
                        WHERE r.status = :status
                        ORDER BY r.requested_at, r.id
                        """)
                .param("reader", reader)
                .param("status", status.name())
                .query(InterventionRequests::row)
                .list();
    }

    /**
     * A DI of another site, or of another requester when {@code anyRequester} is false, is answered
     * like an unknown one.
     */
    InterventionRequest find(UUID reader, UUID id, boolean anyRequester) {
        return jdbc.sql(
                        """
                        SELECT r.* FROM siyana.intervention_requests AS r
                        JOIN siyana.user_sites AS s
                            ON s.site_id = r.site_id AND s.user_id = :reader
                        WHERE r.id = :id AND (:any OR r.requested_by = :reader)
                        """)
                .param("reader", reader)
                .param("id", id)
                .param("any", anyRequester)
                .query(InterventionRequests::row)
                .optional()
                .orElseThrow(NotFound::new);
    }

    /**
     * Decides a submitted DI of the manager's sites. The status condition lets exactly one of two
     * concurrent decisions update the row; the other finds it decided and gets {@link
     * AlreadyDecided}. The assignment row is locked as for a submission.
     */
    @Transactional
    InterventionRequest decide(UUID manager, UUID id, Status decision, String reason) {
        InterventionRequest decided =
                jdbc.sql(
                                """
                                WITH scope AS (
                                    SELECT site_id FROM siyana.user_sites
                                    WHERE user_id = :manager FOR KEY SHARE
                                )
                                UPDATE siyana.intervention_requests
                                SET status = :decision, decided_by = :manager, decided_at = :now,
                                    decision_reason = :reason, version = version + 1
                                WHERE id = :id AND status = 'SUBMITTED'
                                  AND site_id IN (SELECT site_id FROM scope)
                                RETURNING *
                                """)
                        .param("manager", manager)
                        .param("decision", decision.name())
                        .param("now", now())
                        .param("reason", reason)
                        .param("id", id)
                        .query(InterventionRequests::row)
                        .optional()
                        .orElseThrow(() -> {
                            // Throws NotFound outside the manager's sites: only a visible DI is
                            // 409.
                            find(manager, id, true);
                            return new AlreadyDecided();
                        });
        audit.record(
                manager,
                "REQUEST_" + decision.name(),
                RESOURCE,
                id,
                Map.of("status", decided.status(), "reason", reason));
        return decided;
    }

    private OffsetDateTime now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC);
    }

    private static InterventionRequest row(ResultSet row, int index) throws SQLException {
        return new InterventionRequest(
                row.getObject("id", UUID.class),
                row.getObject("site_id", UUID.class),
                row.getObject("equipment_id", UUID.class),
                row.getString("symptom"),
                Severity.valueOf(row.getString("severity")),
                row.getBoolean("machine_stopped"),
                row.getObject("stopped_at", OffsetDateTime.class),
                Status.valueOf(row.getString("status")),
                row.getObject("requested_by", UUID.class),
                row.getObject("requested_at", OffsetDateTime.class),
                row.getObject("decided_by", UUID.class),
                row.getObject("decided_at", OffsetDateTime.class),
                row.getString("decision_reason"),
                row.getLong("version"));
    }
}
