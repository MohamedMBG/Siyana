package ma.siyana.identity;

import com.fasterxml.jackson.annotation.JsonRawValue;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Business audit trail (SOC-05): who changed which resource, when, and the resulting state. */
@Service
public class AuditTrail {
    private final JdbcClient jdbc;
    private final Clock clock;
    private final JsonMapper json;

    AuditTrail(JdbcClient jdbc, Clock clock, JsonMapper json) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.json = json;
    }

    record Event(
            long id,
            Instant occurredAt,
            UUID actorId,
            String action,
            String resourceType,
            UUID resourceId,
            @JsonRawValue String details) {}

    record Page(List<Event> items, Long nextBefore) {
        Page {
            items = List.copyOf(items);
        }

        @Override
        public List<Event> items() {
            return List.copyOf(items);
        }
    }

    /**
     * Records an event in the caller's transaction, so a rolled-back change leaves no event and a
     * committed change always has one. The actor comes from the session, never from a payload.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(
            UUID actor,
            String action,
            String resourceType,
            UUID resourceId,
            Map<String, ?> details) {
        jdbc.sql(
                        """
                        INSERT INTO siyana.audit_events
                            (occurred_at, actor_id, action, resource_type, resource_id, details)
                        VALUES (:at, :actor, :action, :type, :resource, CAST(:details AS jsonb))
                        """)
                .param(
                        "at",
                        clock.instant().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC))
                .param("actor", actor)
                .param("action", action)
                .param("type", resourceType)
                .param("resource", resourceId)
                .param("details", json.writeValueAsString(details))
                .update();
    }

    /**
     * Administration events only, newest first; {@code before} is the id of the oldest event
     * already read, or null. Business events, such as machine changes, stay within the sites of
     * their readers and are not served here (ADR-035, ADR-036).
     */
    @Transactional(readOnly = true)
    Page page(int limit, Long before) {
        var events =
                jdbc.sql(
                                """
                                SELECT id, occurred_at, actor_id, action, resource_type, resource_id,
                                       CAST(details AS text) AS details
                                FROM siyana.audit_events
                                WHERE resource_type IN ('ACCOUNT', 'SITE', 'LINE')
                                    AND (CAST(:before AS bigint) IS NULL OR id < :before)
                                ORDER BY id DESC LIMIT :limit
                                """)
                        .param("before", before)
                        .param("limit", limit + 1)
                        .query((row, index) ->
                                new Event(
                                        row.getLong("id"),
                                        row.getObject("occurred_at", OffsetDateTime.class)
                                                .toInstant(),
                                        row.getObject("actor_id", UUID.class),
                                        row.getString("action"),
                                        row.getString("resource_type"),
                                        row.getObject("resource_id", UUID.class),
                                        row.getString("details")))
                        .list();
        if (events.size() <= limit) {
            return new Page(events, null);
        }
        var items = events.subList(0, limit);
        return new Page(items, items.getLast().id());
    }
}
