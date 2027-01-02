package ma.siyana.preventive;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import ma.siyana.assets.Machines;
import ma.siyana.identity.Accounts;
import ma.siyana.identity.Role;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.SqlArrayValue;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class PreventivePlans {
    private static final ZoneId SITE_ZONE = ZoneId.of("Africa/Casablanca");
    static final LocalDate LAST_DATE = LocalDate.of(9999, 12, 31);
    private final JdbcClient jdbc;
    private final Clock clock;
    private final Accounts accounts;
    private final Machines machines;

    PreventivePlans(JdbcClient jdbc, Clock clock, Accounts accounts, Machines machines) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.accounts = accounts;
        this.machines = machines;
    }

    record Plan(
            UUID id,
            UUID equipmentId,
            UUID siteId,
            int frequencyDays,
            LocalDate anchorDate,
            @JsonIgnore LocalDate nextDueDate,
            boolean active,
            long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt) {}

    record Detail(@JsonUnwrapped Plan plan, List<String> checklist) {}

    record Page(List<Plan> items, UUID nextAfter) {}

    record Rule(int frequencyDays, LocalDate anchorDate, List<String> checklist) {}

    static final class Rejected extends RuntimeException {
        private static final long serialVersionUID = 1L;
        final HttpStatus status;
        final String code;
        final long currentVersion;
        final boolean active;

        Rejected(String code) {
            this(HttpStatus.NOT_FOUND, code, 0, false);
        }

        Rejected(String code, Plan current) {
            this(HttpStatus.CONFLICT, code, current.version(), current.active());
        }

        private Rejected(HttpStatus status, String code, long currentVersion, boolean active) {
            this.status = status;
            this.code = code;
            this.currentVersion = currentVersion;
            this.active = active;
        }
    }

    @Transactional
    Detail create(UUID actor, UUID equipment, Rule rule) {
        accounts.requireLocked(actor, Role.MAINTENANCE_MANAGER);
        UUID site =
                machines.siteOf(equipment)
                        .filter(id -> accounts.hasLockedSite(actor, id))
                        .orElseThrow(() -> new Rejected("EQUIPMENT_NOT_FOUND"));
        OffsetDateTime now = now();
        var plan =
                jdbc.sql(
                                """
                                INSERT INTO siyana.preventive_plans
                                    (id, equipment_id, site_id, frequency_days, anchor_date, next_due_date,
                                     created_by, created_at, updated_at)
                                VALUES (:id, :equipment, :site, :frequency, :anchor, :next, :actor, :now, :now)
                                RETURNING *
                                """)
                        .param("id", UUID.randomUUID())
                        .param("equipment", equipment)
                        .param("site", site)
                        .param("frequency", rule.frequencyDays())
                        .param("anchor", rule.anchorDate())
                        .param(
                                "next",
                                firstDate(
                                        rule.anchorDate(),
                                        rule.frequencyDays(),
                                        siteDay(now.toInstant())))
                        .param("actor", actor)
                        .param("now", now)
                        .query(PreventivePlans::row)
                        .single();
        return replaceChecklist(plan, rule.checklist());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    Page list(UUID actor, UUID after, int limit) {
        accounts.require(actor, Role.MAINTENANCE_MANAGER);
        var sites = accounts.sites(actor);
        if (sites.isEmpty()) return new Page(List.of(), null);
        var rows =
                jdbc.sql(
                                """
                                SELECT * FROM siyana.preventive_plans
                                WHERE site_id IN (:sites) AND (CAST(:after AS uuid) IS NULL OR id > :after)
                                ORDER BY id LIMIT :limit
                                """)
                        .param("sites", sites)
                        .param("after", after)
                        .param("limit", limit + 1)
                        .query(PreventivePlans::row)
                        .list();
        if (rows.size() <= limit) return new Page(rows, null);
        return new Page(List.copyOf(rows.subList(0, limit)), rows.get(limit - 1).id());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    Detail read(UUID actor, UUID id) {
        accounts.require(actor, Role.MAINTENANCE_MANAGER);
        return detail(find(actor, id, false));
    }

    @Transactional
    Detail edit(UUID actor, UUID id, long version, Rule rule) {
        Plan current = forChange(actor, id, version);
        if (!current.active()) throw new Rejected("PREVENTIVE_PLAN_INACTIVE", current);
        OffsetDateTime now = now();
        LocalDate next = current.nextDueDate();
        if (rule.frequencyDays() != current.frequencyDays()
                || !rule.anchorDate().equals(current.anchorDate())) {
            LocalDate today = siteDay(now.toInstant());
            if (next != null && !next.isAfter(today)) {
                throw new Rejected("PREVENTIVE_PLAN_PENDING_DATES", current);
            }
            next = firstDate(rule.anchorDate(), rule.frequencyDays(), today.plusDays(1));
        }
        Plan changed =
                jdbc.sql(
                                """
                                UPDATE siyana.preventive_plans
                                SET frequency_days = :frequency, anchor_date = :anchor, next_due_date = :next,
                                    version = version + 1, updated_at = :now
                                WHERE id = :id RETURNING *
                                """)
                        .param("frequency", rule.frequencyDays())
                        .param("anchor", rule.anchorDate())
                        .param("next", next)
                        .param("now", now)
                        .param("id", id)
                        .query(PreventivePlans::row)
                        .single();
        return replaceChecklist(changed, rule.checklist());
    }

    @Transactional
    Detail deactivate(UUID actor, UUID id, long version) {
        Plan current = forChange(actor, id, version);
        if (!current.active()) return detail(current);
        return detail(
                jdbc.sql(
                                """
                                UPDATE siyana.preventive_plans
                                SET active = false, version = version + 1, updated_at = :now
                                WHERE id = :id RETURNING *
                                """)
                        .param("id", id)
                        .param("now", now())
                        .query(PreventivePlans::row)
                        .single());
    }

    private Plan forChange(UUID actor, UUID id, long version) {
        Plan current = find(actor, id, true);
        if (!accounts.hasLockedSite(actor, current.siteId())) throw notFound();
        accounts.requireLocked(actor, Role.MAINTENANCE_MANAGER);
        if (version != current.version()) throw new Rejected("VERSION_CONFLICT", current);
        return current;
    }

    private Plan find(UUID actor, UUID id, boolean lock) {
        var sites = accounts.sites(actor);
        if (sites.isEmpty()) throw notFound();
        return jdbc.sql(
                        "SELECT * FROM siyana.preventive_plans WHERE id = :id AND site_id IN (:sites)"
                                + (lock ? " FOR NO KEY UPDATE" : ""))
                .param("id", id)
                .param("sites", sites)
                .query(PreventivePlans::row)
                .optional()
                .orElseThrow(PreventivePlans::notFound);
    }

    private Detail detail(Plan plan) {
        var checklist =
                jdbc.sql(
                                """
                                SELECT label FROM siyana.checklist_items WHERE plan_id = :id ORDER BY position
                                """)
                        .param("id", plan.id())
                        .query(String.class)
                        .list();
        return new Detail(plan, checklist);
    }

    private Detail replaceChecklist(Plan plan, List<String> labels) {
        jdbc.sql("DELETE FROM siyana.checklist_items WHERE plan_id = :id")
                .param("id", plan.id())
                .update();
        jdbc.sql(
                        """
                        INSERT INTO siyana.checklist_items (plan_id, position, label)
                        SELECT :id, position, label
                        FROM unnest(CAST(:labels AS text[])) WITH ORDINALITY AS item(label, position)
                        """)
                .param("id", plan.id())
                .param("labels", new SqlArrayValue("text", labels.toArray()))
                .update();
        return new Detail(plan, labels);
    }

    private OffsetDateTime now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC);
    }

    static LocalDate siteDay(Instant instant) {
        return instant.atZone(SITE_ZONE).toLocalDate();
    }

    static OffsetDateTime deadline(LocalDate due) {
        return due.plusDays(1)
                .atStartOfDay(SITE_ZONE)
                .toInstant()
                .minus(1, ChronoUnit.MINUTES)
                .atOffset(ZoneOffset.UTC);
    }

    static LocalDate firstDate(LocalDate anchor, int interval, LocalDate from) {
        long days = Math.max(0, ChronoUnit.DAYS.between(anchor, from));
        LocalDate aligned = anchor.plusDays(((days + interval - 1) / interval) * interval);
        return aligned.isAfter(LAST_DATE) ? null : aligned;
    }

    private static Rejected notFound() {
        return new Rejected("PREVENTIVE_PLAN_NOT_FOUND");
    }

    private static Plan row(ResultSet row, int index) throws SQLException {
        return new Plan(
                row.getObject("id", UUID.class),
                row.getObject("equipment_id", UUID.class),
                row.getObject("site_id", UUID.class),
                row.getInt("frequency_days"),
                row.getObject("anchor_date", LocalDate.class),
                row.getObject("next_due_date", LocalDate.class),
                row.getBoolean("active"),
                row.getLong("version"),
                row.getObject("created_at", OffsetDateTime.class),
                row.getObject("updated_at", OffsetDateTime.class));
    }
}
