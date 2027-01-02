package ma.siyana.workorders;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.siyana.identity.Accounts;
import ma.siyana.identity.AuditTrail;
import ma.siyana.identity.Role;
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

    private final Accounts accounts;
    private final FailureEpisodes episodes;

    InterventionRequests(
            JdbcClient jdbc,
            Clock clock,
            AuditTrail audit,
            Accounts accounts,
            FailureEpisodes episodes) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.audit = audit;
        this.accounts = accounts;
        this.episodes = episodes;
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
            long version,
            @JsonInclude(JsonInclude.Include.NON_NULL) UUID failureEpisodeId) {}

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
                .query((row, index) -> row(row, false))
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
                .query((row, index) -> row(row, anyRequester))
                .optional()
                .orElseThrow(NotFound::new);
    }

    /**
     * Decides a submitted DI of the manager's sites. The row lock lets exactly one of two
     * concurrent decisions through; the other then reads it decided and gets {@link
     * AlreadyDecided}. The DI is locked before the assignment and the episode.
     */
    @Transactional
    InterventionRequest decide(
            UUID manager, UUID id, Status decision, String reason, FailureEpisodes.Choice choice) {
        var request =
                jdbc.sql(
                                """
                                SELECT r.* FROM siyana.intervention_requests r
                                WHERE r.id = :id AND EXISTS (
                                    SELECT 1 FROM siyana.user_sites s WHERE s.user_id = :manager AND s.site_id = r.site_id
                                )
                                FOR UPDATE OF r
                                """)
                        .param("id", id)
                        .param("manager", manager)
                        .query(InterventionRequests::row)
                        .optional()
                        .orElseThrow(NotFound::new);
        if (!accounts.hasLockedSite(manager, request.siteId())) throw new NotFound();
        accounts.requireLocked(manager, Role.MAINTENANCE_MANAGER);
        if (request.status() != Status.SUBMITTED) throw new AlreadyDecided();
        OffsetDateTime now = now();
        UUID episode =
                decision == Status.ACCEPTED ? episodes.choose(manager, request, choice, now) : null;
        var decided =
                jdbc.sql(
                                """
                                UPDATE siyana.intervention_requests
                                SET status = :decision, decided_by = :manager, decided_at = :now, decision_reason = :reason,
                                    version = version + 1, failure_episode_id = :episode
                                WHERE id = :id RETURNING *
                                """)
                        .param("decision", decision.name())
                        .param("manager", manager)
                        .param("now", now)
                        .param("reason", reason)
                        .param("episode", episode)
                        .param("id", id)
                        .query(InterventionRequests::row)
                        .single();
        Map<String, Object> details =
                new HashMap<>(Map.of("status", decided.status(), "reason", reason));
        if (episode != null) details.put("failureEpisodeId", episode);
        audit.record(manager, "REQUEST_" + decision.name(), RESOURCE, id, details);
        return decided;
    }

    private OffsetDateTime now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC);
    }

    private static InterventionRequest row(ResultSet row, int index) throws SQLException {
        return row(row, true);
    }

    private static InterventionRequest row(ResultSet row, boolean showEpisode) throws SQLException {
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
                row.getLong("version"),
                showEpisode ? row.getObject("failure_episode_id", UUID.class) : null);
    }
}
