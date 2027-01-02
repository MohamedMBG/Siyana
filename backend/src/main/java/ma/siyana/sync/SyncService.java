package ma.siyana.sync;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import ma.siyana.JsonRequests;
import ma.siyana.identity.Accounts;
import ma.siyana.identity.Role;
import ma.siyana.workorders.WorkOrderReportAccess;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.SqlArrayValue;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SyncService {
    // Keeps the pilot rows `w` whose OT is on one of the assigned account's sites (SOC-02). A G2
    // row without an OT never matches.
    private static final String SITE_SCOPE =
            """
            join siyana.work_orders o on o.id = w.id
            join siyana.user_sites s on s.site_id = o.site_id and s.user_id = w.account_id
            """;
    private final JdbcClient jdbc;
    private final Clock clock;

    private final Accounts accounts;
    private final WorkOrderReportAccess reportAccess;

    public SyncService(
            JdbcClient jdbc, Clock clock, Accounts accounts, WorkOrderReportAccess reportAccess) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.accounts = accounts;
        this.reportAccess = reportAccess;
    }

    public record Operation(
            UUID deviceId,
            UUID operationId,
            UUID workOrderId,
            Long baseVersion,
            String observedAt,
            String narrative) {}

    public record Ack(UUID operationId, long revision, long version) {}

    /**
     * A journal entry: a note, a report ({@code type} WORK_REPORT) or a time entry ({@code type}
     * WORK_TIME, ADR-043). The journal returns every accepted revision of a report, the initial
     * load only its current state. The fields that do not apply to the entry are left out of the
     * JSON.
     */
    public record Change(
            long revision,
            UUID operationId,
            UUID workOrderId,
            long version,
            @JsonInclude(JsonInclude.Include.NON_NULL) String narrative,
            OffsetDateTime observedAt,
            OffsetDateTime receivedAt,
            @JsonInclude(JsonInclude.Include.NON_NULL) String type,
            @JsonInclude(JsonInclude.Include.NON_NULL) Long reportVersion,
            @JsonInclude(JsonInclude.Include.NON_NULL) String diagnosis,
            @JsonInclude(JsonInclude.Include.NON_NULL) String actions,
            @JsonInclude(JsonInclude.Include.NON_NULL) UUID entryId,
            @JsonInclude(JsonInclude.Include.NON_NULL) OffsetDateTime startedAt,
            @JsonInclude(JsonInclude.Include.NON_NULL) Integer durationMinutes) {}

    public record Page(
            int protocolVersion, List<Change> changes, long nextCursor, boolean hasMore) {
        public Page {
            changes = List.copyOf(changes);
        }

        @Override
        public List<Change> changes() {
            return List.copyOf(changes);
        }
    }

    public record Equipment(UUID id, String name) {}

    private record Applied(
            UUID deviceId,
            UUID workOrderId,
            long baseVersion,
            String narrative,
            OffsetDateTime observedAt,
            long revision,
            long acknowledgedVersion) {}

    static boolean validNarrative(String narrative) {
        return narrative != null
                && !narrative.isBlank()
                && narrative.codePointCount(0, narrative.length()) <= 4000
                && narrative
                        .codePoints()
                        .noneMatch(cp ->
                                cp == 0
                                        || (cp >= Character.MIN_SURROGATE
                                                && cp <= Character.MAX_SURROGATE));
    }

    /** Records the device for the account (SYN-01); a repeat only moves the last registration. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void registerDevice(UUID account, String deviceId) {
        accounts.requireLocked(account, Role.TECHNICIAN);
        UUID device = JsonRequests.uuid(deviceId);
        jdbc.sql(
                        """
                        insert into siyana.sync_devices
                            (account_id, device_id, registered_at, last_registered_at)
                        values (:account, :device, :now, :now)
                        on conflict (account_id, device_id)
                            do update set last_registered_at = excluded.last_registered_at
                        """)
                .param("account", account)
                .param("device", device)
                .param(
                        "now",
                        clock.instant().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC))
                .update();
    }

    @Transactional
    public Ack submit(UUID account, Operation operation) {
        if (operation == null
                || operation.deviceId() == null
                || operation.operationId() == null
                || operation.workOrderId() == null
                || operation.baseVersion() == null
                || operation.baseVersion() < 0
                || !validNarrative(operation.narrative())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "INVALID_OPERATION");
        }
        OffsetDateTime observedAt = parseObservedAt(operation.observedAt());
        UUID order = operation.workOrderId();
        lockJournal(jdbc);
        // Locking the role and the site assignment makes a concurrent removal wait for this commit.
        accounts.requireLocked(account, Role.TECHNICIAN);
        long version =
                jdbc.sql(
                                """
                                select w.version from siyana.sync_work_order w
                                """
                                        + SITE_SCOPE
                                        + """
                                        where w.id = :order and w.account_id = :account
                                        for update of w for key share of s
                                        """)
                        .param("order", order)
                        .param("account", account)
                        .query(Long.class)
                        .optional()
                        .orElseThrow(() ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND, "WORK_ORDER_NOT_FOUND"));
        var existing =
                jdbc.sql(
                                """
                                select device_id, work_order_id, base_version, narrative, observed_at,
                                       revision, acknowledged_version
                                from siyana.sync_report
                                where account_id = :account and operation_id = :operation
                                """)
                        .param("account", account)
                        .param("operation", operation.operationId())
                        .query((row, index) ->
                                new Applied(
                                        row.getObject("device_id", UUID.class),
                                        row.getObject("work_order_id", UUID.class),
                                        row.getLong("base_version"),
                                        row.getString("narrative"),
                                        row.getObject("observed_at", OffsetDateTime.class),
                                        row.getLong("revision"),
                                        row.getLong("acknowledged_version")))
                        .optional();
        if (existing.isPresent()) {
            var applied = existing.orElseThrow();
            if (!applied.deviceId().equals(operation.deviceId())
                    || !applied.workOrderId().equals(order)
                    || applied.baseVersion() != operation.baseVersion()
                    || !Objects.equals(applied.observedAt(), observedAt)
                    || !applied.narrative().equals(operation.narrative())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "OPERATION_ID_REUSED");
            }
            return new Ack(
                    operation.operationId(), applied.revision(), applied.acknowledgedVersion());
        }
        if (operationAlreadyUsed(jdbc, account, operation.operationId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "OPERATION_ID_REUSED");
        }
        if (observedAt == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "INVALID_OPERATION");
        }

        long revision = nextRevision(jdbc);
        // The note row also serves as its journal entry and original receipt.
        jdbc.sql(
                        """
                        insert into siyana.sync_report (revision, account_id, device_id, operation_id,
                            work_order_id, base_version, narrative, observed_at, received_at, acknowledged_version)
                        values (:revision, :account, :device, :operation, :order, :base, :narrative,
                            :observed, :received, :version)
                        """)
                .param("revision", revision)
                .param("account", account)
                .param("device", operation.deviceId())
                .param("operation", operation.operationId())
                .param("order", order)
                .param("base", operation.baseVersion())
                .param("narrative", operation.narrative())
                .param("observed", observedAt)
                .param(
                        "received",
                        clock.instant().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC))
                .param("version", version)
                .update();
        return new Ack(operation.operationId(), revision, version);
    }

    static OffsetDateTime parseObservedAt(String value) {
        // A missing date is allowed only when replaying a receipt from the old pilot.
        if (value == null) return null;
        try {
            return JsonRequests.instant(value);
        } catch (JsonRequests.Invalid invalid) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "INVALID_OPERATION", invalid);
        }
    }

    // Publishing transactions acquire the clock before any other lock and hold it through commit.
    static void lockJournal(JdbcClient jdbc) {
        jdbc.sql("select revision from siyana.sync_clock where singleton for update")
                .query(Long.class)
                .single();
    }

    static long nextRevision(JdbcClient jdbc) {
        return jdbc.sql(
                        """
                        update siyana.sync_clock set revision = revision + 1 where singleton
                        returning revision
                        """)
                .query(Long.class)
                .single();
    }

    static boolean operationAlreadyUsed(JdbcClient jdbc, UUID account, UUID operation) {
        return jdbc.sql(
                        """
                        select exists (
                            select 1 from siyana.sync_report
                            where account_id = :account and operation_id = :operation
                            union all
                            select 1 from siyana.work_report_operations
                            where account_id = :account and operation_id = :operation
                            union all
                            select 1 from siyana.work_time_entries
                            where account_id = :account and operation_id = :operation
                        )
                        """)
                .param("account", account)
                .param("operation", operation)
                .query(Boolean.class)
                .single();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page changes(
            UUID account,
            long cursor,
            long limit,
            boolean includeWorkReports,
            boolean includeWorkTimes) {
        accounts.require(account, Role.TECHNICIAN);
        long watermark =
                jdbc.sql("select revision from siyana.sync_clock where singleton")
                        .query(Long.class)
                        .single();
        if (cursor < 0 || cursor > watermark || limit < 1 || limit > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "INVALID_CURSOR_OR_LIMIT");
        }
        int pageSize = (int) limit;
        List<Change> rows =
                journal(
                        account,
                        cursor,
                        watermark,
                        pageSize + 1,
                        includeWorkReports ? ReportChanges.ALL : ReportChanges.NONE,
                        includeWorkTimes,
                        false);
        boolean more = rows.size() > pageSize;
        return new Page(
                0,
                rows.subList(0, Math.min(rows.size(), pageSize)),
                more ? rows.get(pageSize - 1).revision() : watermark,
                more);
    }

    private enum ReportChanges {
        NONE,
        CURRENT,
        ALL
    }

    private List<Change> journal(
            UUID account,
            long cursor,
            long watermark,
            int limit,
            ReportChanges reports,
            boolean includeWorkTimes,
            boolean activeOrdersOnly) {
        List<UUID> visibleOrders =
                reports != ReportChanges.NONE || includeWorkTimes
                        ? reportAccess.visibleOrderIds(account, activeOrdersOnly)
                        : List.of();
        return jdbc.sql(
                        """
                        select r.revision, r.operation_id, r.work_order_id,
                               r.acknowledged_version as version, r.narrative, r.observed_at,
                               r.received_at, cast(null as text) as type,
                               cast(null as bigint) as report_version,
                               cast(null as text) as diagnosis, cast(null as text) as actions,
                               cast(null as uuid) as entry_id, cast(null as timestamptz) as started_at,
                               cast(null as integer) as duration_minutes
                        from siyana.sync_report r
                        join siyana.sync_work_order w on w.id = r.work_order_id
                        """
                                + SITE_SCOPE
                                + """
                                where r.account_id = :account and w.account_id = :account
                                  and r.revision > :cursor and r.revision <= :watermark
                                union all
                                select k.revision, k.operation_id, k.work_order_id, w.version,
                                       cast(null as text), k.observed_at, k.received_at,
                                       'WORK_REPORT', k.acknowledged_version, k.diagnosis, k.actions,
                                       null, null, null
                                from siyana.work_report_operations k
                                join siyana.work_reports report
                                  on report.work_order_id = k.work_order_id
                                  and report.technician_id = k.account_id
                                join siyana.sync_work_order w on w.id = k.work_order_id
                                where k.account_id = :account and w.account_id = :account
                                  and k.work_order_id = any(:reportOrders)
                                  and (not :currentReportsOnly or report.revision = k.revision)
                                  and k.revision > :cursor and k.revision <= :watermark
                                union all
                                select t.revision, t.operation_id, t.work_order_id, w.version,
                                       null, t.observed_at, t.received_at, 'WORK_TIME',
                                       null, null, null, t.entry_id, t.started_at, t.duration_minutes
                                from siyana.work_time_entries t
                                join siyana.sync_work_order w on w.id = t.work_order_id
                                where t.account_id = :account and w.account_id = :account
                                  and t.work_order_id = any(:timeOrders)
                                  and t.revision > :cursor and t.revision <= :watermark
                                order by revision limit :limit
                                """)
                .param("account", account)
                .param("cursor", cursor)
                .param("watermark", watermark)
                .param("limit", limit)
                .param(
                        "reportOrders",
                        new SqlArrayValue(
                                "uuid",
                                reports == ReportChanges.NONE
                                        ? new Object[0]
                                        : visibleOrders.toArray()))
                .param("currentReportsOnly", reports == ReportChanges.CURRENT)
                .param(
                        "timeOrders",
                        new SqlArrayValue(
                                "uuid", includeWorkTimes ? visibleOrders.toArray() : new Object[0]))
                .query((row, index) ->
                        new Change(
                                row.getLong("revision"),
                                row.getObject("operation_id", UUID.class),
                                row.getObject("work_order_id", UUID.class),
                                row.getLong("version"),
                                row.getString("narrative"),
                                row.getObject("observed_at", OffsetDateTime.class),
                                row.getObject("received_at", OffsetDateTime.class),
                                row.getString("type"),
                                row.getObject("report_version", Long.class),
                                row.getString("diagnosis"),
                                row.getString("actions"),
                                row.getObject("entry_id", UUID.class),
                                row.getObject("started_at", OffsetDateTime.class),
                                row.getObject("duration_minutes", Integer.class)))
                .list();
    }

    private static final int SNAPSHOT_LIMIT = 500;

    public record Bootstrap(
            UUID accountId,
            List<WorkOrder> workOrders,
            List<Machine> equipment,
            List<Change> changes,
            long nextCursor) {
        public Bootstrap {
            workOrders = List.copyOf(workOrders);
            equipment = List.copyOf(equipment);
            changes = List.copyOf(changes);
        }

        @Override
        public List<WorkOrder> workOrders() {
            return List.copyOf(workOrders);
        }

        @Override
        public List<Machine> equipment() {
            return List.copyOf(equipment);
        }

        @Override
        public List<Change> changes() {
            return List.copyOf(changes);
        }
    }

    /**
     * Reads the account's round, machines, visible notes, requested reports and journal watermark
     * in one snapshot (SYN-01, MOB-01). Reports and times are those of the OTs of the round, so
     * that finished work never fills the load. A collection over the limit refuses the whole load.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Bootstrap bootstrap(UUID account, boolean includeWorkReports, boolean includeWorkTimes) {
        accounts.require(account, Role.TECHNICIAN);
        long watermark =
                jdbc.sql("select revision from siyana.sync_clock where singleton")
                        .query(Long.class)
                        .single();
        var changes =
                journal(
                        account,
                        0,
                        watermark,
                        SNAPSHOT_LIMIT + 1,
                        includeWorkReports ? ReportChanges.CURRENT : ReportChanges.NONE,
                        includeWorkTimes,
                        true);
        var orders = workOrders(account);
        if (orders.size() > SNAPSHOT_LIMIT || changes.size() > SNAPSHOT_LIMIT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "SNAPSHOT_TOO_LARGE");
        }
        // At most one machine per listed work order, so the machines stay within the limit.
        return new Bootstrap(account, orders, machines(account), changes, watermark);
    }

    public record WorkOrder(
            UUID id,
            long version,
            String equipmentName,
            UUID equipmentId,
            String kind,
            String priority,
            String status,
            OffsetDateTime dueAt,
            OffsetDateTime plannedAt) {}

    public record Machine(
            UUID id,
            String code,
            String name,
            String model,
            String serialNumber,
            String criticality,
            String state,
            String location,
            UUID siteId,
            UUID lineId) {}

    // The OTs that reach the technician: assigned to the account on its sites, planned or started.
    // Any other OT leaves the list; its notes stay in the journal (ADR-038).
    private static final String ROUND =
            """
            from siyana.sync_work_order w
            """
                    + SITE_SCOPE
                    + """
                    where w.account_id = :account
                      and o.status in ('PLANNED', 'IN_PROGRESS', 'WAITING_PART')
                    """;

    private List<WorkOrder> workOrders(UUID account) {
        return jdbc.sql(
                        """
                        select w.id, w.version, w.equipment_name, o.equipment_id, o.kind, o.priority,
                               o.status, o.due_at, o.planned_at
                        """
                                + ROUND
                                + "order by o.planned_at, w.id limit :limit")
                .param("account", account)
                .param("limit", SNAPSHOT_LIMIT + 1)
                .query((row, index) ->
                        new WorkOrder(
                                row.getObject("id", UUID.class),
                                row.getLong("version"),
                                row.getString("equipment_name"),
                                row.getObject("equipment_id", UUID.class),
                                row.getString("kind"),
                                row.getString("priority"),
                                row.getString("status"),
                                row.getObject("due_at", OffsetDateTime.class),
                                row.getObject("planned_at", OffsetDateTime.class)))
                .list();
    }

    private List<Machine> machines(UUID account) {
        return jdbc.sql(
                        """
                        select e.id, e.code, e.name, e.model, e.serial_number, e.criticality, e.state,
                               e.location, e.site_id, e.line_id
                        from siyana.equipment e
                        where e.id in (select o.equipment_id
                        """
                                + ROUND
                                + ") order by upper(e.code)")
                .param("account", account)
                .query((row, index) ->
                        new Machine(
                                row.getObject("id", UUID.class),
                                row.getString("code"),
                                row.getString("name"),
                                row.getString("model"),
                                row.getString("serial_number"),
                                row.getString("criticality"),
                                row.getString("state"),
                                row.getString("location"),
                                row.getObject("site_id", UUID.class),
                                row.getObject("line_id", UUID.class)))
                .list();
    }

    // Each work order carries its own copy of the name, so one id can have several.
    // min() only makes the choice deterministic; it is not the most recent name.
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<Equipment> equipment(UUID account) {
        accounts.require(account, Role.TECHNICIAN);
        return jdbc.sql(
                        """
                        select w.equipment_id, min(w.equipment_name) as equipment_name
                        from siyana.sync_work_order w
                        """
                                + SITE_SCOPE
                                + """
                                where w.account_id = :account and o.status <> 'CANCELLED'
                                group by w.equipment_id
                                order by equipment_name, w.equipment_id
                                """)
                .param("account", account)
                .query((row, index) ->
                        new Equipment(
                                row.getObject("equipment_id", UUID.class),
                                row.getString("equipment_name")))
                .list();
    }
}
