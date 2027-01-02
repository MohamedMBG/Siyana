package ma.siyana.assets;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import ma.siyana.identity.AuditTrail;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Machine records (EQ-01) within the caller's sites. A machine, or a line, of a site not assigned
 * to the caller is answered like an unknown one, so nothing is revealed about other sites.
 */
@Service
public class Machines {
    private final JdbcClient jdbc;
    private final AuditTrail audit;

    Machines(JdbcClient jdbc, AuditTrail audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    /** The site is immutable for an existing machine. */
    public Optional<UUID> siteOf(UUID equipment) {
        return jdbc.sql("SELECT site_id FROM siyana.equipment WHERE id = :id")
                .param("id", equipment)
                .query(UUID.class)
                .optional();
    }

    static final class NotFound extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    static final class LineNotFound extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    static final class CodeTaken extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    static final class VersionConflict extends RuntimeException {
        private static final long serialVersionUID = 1L;
        private final long current;

        VersionConflict(long current) {
            this.current = current;
        }

        long current() {
            return current;
        }
    }

    /** The three levels of ADR-036. */
    enum Criticality {
        HIGH,
        MEDIUM,
        LOW
    }

    /** In or out of service; archiving is a separate matter (EQ-05). */
    enum State {
        IN_SERVICE,
        OUT_OF_SERVICE
    }

    /** Editable fields; model and serial number are optional (null). */
    record Fields(
            String code,
            String name,
            String model,
            String serialNumber,
            Criticality criticality,
            State state,
            String location) {}

    record Machine(
            UUID id,
            UUID siteId,
            UUID lineId,
            String code,
            String name,
            String model,
            String serialNumber,
            Criticality criticality,
            State state,
            String location,
            long version) {}

    /** The minimal read of the operator (CDC, section 3). */
    record Summary(UUID id, UUID siteId, UUID lineId, String code, String name) {
        Summary(Machine machine) {
            this(machine.id(), machine.siteId(), machine.lineId(), machine.code(), machine.name());
        }
    }

    /**
     * Creates the machine on the line's site if that site is assigned to the author. Locking the
     * assignment row makes a concurrent site removal wait for this insert, or refuses the insert
     * once the removal has committed.
     */
    @Transactional
    Machine create(UUID author, UUID line, Fields fields) {
        Machine created;
        try {
            created =
                    bind(
                                    jdbc.sql(
                                            """
                                            INSERT INTO siyana.equipment
                                                (id, site_id, line_id, code, name, model,
                                                 serial_number, criticality, state, location)
                                            SELECT :id, l.site_id, l.id, :code, :name, :model,
                                                   :serial, :criticality, :state, :location
                                            FROM siyana.production_lines AS l
                                            JOIN siyana.user_sites AS s
                                                ON s.site_id = l.site_id AND s.user_id = :author
                                            WHERE l.id = :line
                                            FOR KEY SHARE OF s
                                            RETURNING *
                                            """),
                                    fields)
                            .param("id", UUID.randomUUID())
                            .param("author", author)
                            .param("line", line)
                            .query(Machines::row)
                            .optional()
                            .orElseThrow(LineNotFound::new);
        } catch (DuplicateKeyException taken) {
            throw new CodeTaken();
        }
        audit.record(author, "EQUIPMENT_CREATED", "EQUIPMENT", created.id(), details(created));
        return created;
    }

    /**
     * Replaces the editable fields if {@code version} is the current one. The site and the line
     * stay unchanged.
     */
    @Transactional
    Machine update(UUID author, UUID id, Fields fields, long version) {
        long current =
                jdbc.sql(
                                """
                                SELECT e.version FROM siyana.equipment AS e
                                JOIN siyana.user_sites AS s
                                    ON s.site_id = e.site_id AND s.user_id = :author
                                WHERE e.id = :id
                                FOR NO KEY UPDATE OF e FOR KEY SHARE OF s
                                """)
                        .param("author", author)
                        .param("id", id)
                        .query(Long.class)
                        .optional()
                        .orElseThrow(NotFound::new);
        if (current != version) {
            throw new VersionConflict(current);
        }
        Machine updated;
        try {
            updated =
                    bind(
                                    jdbc.sql(
                                            """
                                            UPDATE siyana.equipment
                                            SET code = :code, name = :name, model = :model,
                                                serial_number = :serial,
                                                criticality = :criticality, state = :state,
                                                location = :location, version = version + 1
                                            WHERE id = :id
                                            RETURNING *
                                            """),
                                    fields)
                            .param("id", id)
                            .query(Machines::row)
                            .single();
        } catch (DuplicateKeyException taken) {
            throw new CodeTaken();
        }
        audit.record(author, "EQUIPMENT_UPDATED", "EQUIPMENT", id, details(updated));
        return updated;
    }

    Machine find(UUID reader, UUID id) {
        return jdbc.sql(
                        """
                        SELECT e.* FROM siyana.equipment AS e
                        WHERE e.id = :id AND EXISTS (
                            SELECT 1 FROM siyana.user_sites AS s
                            WHERE s.user_id = :reader AND s.site_id = e.site_id)
                        """)
                .param("id", id)
                .param("reader", reader)
                .query(Machines::row)
                .optional()
                .orElseThrow(NotFound::new);
    }

    /**
     * Machines of the reader's sites, sorted by code. A null filter is not applied; a site or line
     * outside the reader's sites, or a line of another site than {@code site}, gives an empty list.
     */
    List<Machine> list(UUID reader, UUID site, UUID line) {
        return jdbc.sql(
                        """
                        SELECT e.* FROM siyana.equipment AS e
                        WHERE EXISTS (
                                SELECT 1 FROM siyana.user_sites AS s
                                WHERE s.user_id = :reader AND s.site_id = e.site_id)
                            AND (CAST(:site AS uuid) IS NULL OR e.site_id = :site)
                            AND (CAST(:line AS uuid) IS NULL OR e.line_id = :line)
                        ORDER BY upper(e.code)
                        """)
                .param("reader", reader)
                .param("site", site)
                .param("line", line)
                .query(Machines::row)
                .list();
    }

    private static JdbcClient.StatementSpec bind(JdbcClient.StatementSpec sql, Fields fields) {
        return sql.param("code", fields.code())
                .param("name", fields.name())
                .param("model", fields.model())
                .param("serial", fields.serialNumber())
                .param("criticality", fields.criticality().name())
                .param("state", fields.state().name())
                .param("location", fields.location());
    }

    // Map.of refuses the null of an absent model or serial number.
    private static Map<String, Object> details(Machine machine) {
        var details = new LinkedHashMap<String, Object>();
        details.put("siteId", machine.siteId());
        details.put("lineId", machine.lineId());
        details.put("code", machine.code());
        details.put("name", machine.name());
        details.put("model", machine.model());
        details.put("serialNumber", machine.serialNumber());
        details.put("criticality", machine.criticality());
        details.put("state", machine.state());
        details.put("location", machine.location());
        details.put("version", machine.version());
        return details;
    }

    private static Machine row(ResultSet row, int index) throws SQLException {
        return new Machine(
                row.getObject("id", UUID.class),
                row.getObject("site_id", UUID.class),
                row.getObject("line_id", UUID.class),
                row.getString("code"),
                row.getString("name"),
                row.getString("model"),
                row.getString("serial_number"),
                Criticality.valueOf(row.getString("criticality")),
                State.valueOf(row.getString("state")),
                row.getString("location"),
                row.getLong("version"));
    }
}
