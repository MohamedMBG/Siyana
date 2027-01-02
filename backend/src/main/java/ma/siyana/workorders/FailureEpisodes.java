package ma.siyana.workorders;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.siyana.JsonRequests;
import ma.siyana.assets.Machines;
import ma.siyana.identity.Accounts;
import ma.siyana.identity.AuditTrail;
import ma.siyana.identity.Role;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
class FailureEpisodes {
    private final JdbcClient jdbc;
    private final Accounts accounts;
    private final Machines machines;
    private final AuditTrail audit;

    FailureEpisodes(JdbcClient jdbc, Accounts accounts, Machines machines, AuditTrail audit) {
        this.jdbc = jdbc;
        this.accounts = accounts;
        this.machines = machines;
        this.audit = audit;
    }

    record Choice(UUID id, OffsetDateTime startedAt, String startReason) {}

    record Episode(
            UUID id,
            UUID equipmentId,
            UUID siteId,
            OffsetDateTime startedAt,
            OffsetDateTime validatedAt,
            UUID validatedBy,
            OffsetDateTime restoredAt,
            UUID restoredBy,
            long version) {}

    record Page(List<Episode> items, UUID nextAfter) {}

    static final class Rejected extends RuntimeException {
        private static final long serialVersionUID = 1L;
        final HttpStatus status;
        final String code;

        Rejected(HttpStatus status, String code) {
            this.status = status;
            this.code = code;
        }
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    Page list(UUID reader, UUID equipment, UUID after, int limit) {
        accounts.require(reader, Role.MAINTENANCE_MANAGER);
        var sites = accounts.sites(reader);
        UUID site =
                machines.siteOf(equipment)
                        .filter(sites::contains)
                        .orElseThrow(WorkOrders.EquipmentNotFound::new);
        var rows =
                jdbc.sql(
                                """
                                SELECT * FROM siyana.failure_episodes
                                WHERE site_id = :site AND equipment_id = :equipment
                                  AND (CAST(:after AS uuid) IS NULL OR id > CAST(:after AS uuid))
                                ORDER BY id LIMIT :limit
                                """)
                        .param("site", site)
                        .param("equipment", equipment)
                        .param("after", after)
                        .param("limit", limit + 1)
                        .query(FailureEpisodes::row)
                        .list();
        if (rows.size() <= limit) return new Page(rows, null);
        return new Page(List.copyOf(rows.subList(0, limit)), rows.get(limit - 1).id());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    Episode read(UUID reader, UUID id) {
        accounts.require(reader, Role.MAINTENANCE_MANAGER);
        var sites = accounts.sites(reader);
        if (sites.isEmpty()) throw notFound();
        return jdbc.sql(
                        "SELECT * FROM siyana.failure_episodes WHERE id = :id AND site_id IN (:sites)")
                .param("id", id)
                .param("sites", sites)
                .query(FailureEpisodes::row)
                .optional()
                .orElseThrow(FailureEpisodes::notFound);
    }

    /** The accepted request and its audit commit with the episode or roll back together. */
    @Transactional(propagation = Propagation.MANDATORY)
    UUID choose(
            UUID manager,
            InterventionRequests.InterventionRequest request,
            Choice choice,
            OffsetDateTime now) {
        if (choice == null) {
            if (request.machineStopped()) throw new JsonRequests.Invalid();
            return null;
        }
        if (choice.id() != null) {
            UUID equipment =
                    jdbc.sql(
                                    """
                                    SELECT equipment_id FROM siyana.failure_episodes WHERE id = :id AND site_id = :site
                                    """)
                            .param("id", choice.id())
                            .param("site", request.siteId())
                            .query(UUID.class)
                            .optional()
                            .orElseThrow(FailureEpisodes::notFound);
            if (!equipment.equals(request.equipmentId())) {
                throw new Rejected(HttpStatus.BAD_REQUEST, "FAILURE_EPISODE_EQUIPMENT_MISMATCH");
            }
            return choice.id();
        }
        if (!request.machineStopped() || choice.startedAt().isAfter(now))
            throw new JsonRequests.Invalid();
        boolean changed = !choice.startedAt().isEqual(request.stoppedAt());
        if (changed && choice.startReason() == null) throw new JsonRequests.Invalid();
        UUID id =
                jdbc.sql(
                                """
                                INSERT INTO siyana.failure_episodes (id, equipment_id, site_id, started_at, validated_by, validated_at)
                                VALUES (:id, :equipment, :site, :start, :manager, :now)
                                ON CONFLICT (equipment_id) WHERE restored_at IS NULL DO NOTHING
                                RETURNING id
                                """)
                        .param("id", UUID.randomUUID())
                        .param("equipment", request.equipmentId())
                        .param("site", request.siteId())
                        .param("start", choice.startedAt())
                        .param("manager", manager)
                        .param("now", now)
                        .query(UUID.class)
                        .optional()
                        .orElseThrow(() ->
                                new Rejected(HttpStatus.CONFLICT, "FAILURE_EPISODE_ALREADY_OPEN"));
        Map<String, Object> details =
                new HashMap<>(
                        Map.of(
                                "requestId",
                                request.id(),
                                "declaredStoppedAt",
                                request.stoppedAt(),
                                "startedAt",
                                choice.startedAt()));
        if (changed) details.put("startReason", choice.startReason());
        audit.record(manager, "FAILURE_EPISODE_STARTED", "FAILURE_EPISODE", id, details);
        return id;
    }

    private static Rejected notFound() {
        return new Rejected(HttpStatus.NOT_FOUND, "FAILURE_EPISODE_NOT_FOUND");
    }

    private static Episode row(ResultSet row, int index) throws SQLException {
        return new Episode(
                row.getObject("id", UUID.class),
                row.getObject("equipment_id", UUID.class),
                row.getObject("site_id", UUID.class),
                row.getObject("started_at", OffsetDateTime.class),
                row.getObject("validated_at", OffsetDateTime.class),
                row.getObject("validated_by", UUID.class),
                row.getObject("restored_at", OffsetDateTime.class),
                row.getObject("restored_by", UUID.class),
                row.getLong("version"));
    }
}
