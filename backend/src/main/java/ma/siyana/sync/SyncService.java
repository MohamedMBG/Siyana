package ma.siyana.sync;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import ma.siyana.JsonRequests;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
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

    public SyncService(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public record Operation(
            UUID deviceId,
            UUID operationId,
            UUID workOrderId,
            Long baseVersion,
            String observedAt,
            String narrative) {}

    public record Ack(UUID operationId, long revision, long version) {}

    public record Change(
            long revision,
            UUID operationId,
            UUID workOrderId,
            long version,
            String narrative,
            OffsetDateTime observedAt,
            OffsetDateTime receivedAt) {}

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

    private static boolean validNarrative(String narrative) {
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
        // Always take the clock first; every publishing transaction holds it through commit.
        jdbc.sql("select revision from siyana.sync_clock where singleton for update")
                .query(Long.class)
                .single();
        // Locking the site assignment makes a concurrent site removal wait for this commit.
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
        if (observedAt == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "INVALID_OPERATION");
        }

        long revision =
                jdbc.sql(
                                """
                                update siyana.sync_clock set revision = revision + 1 where singleton
                                returning revision
                                """)
                        .query(Long.class)
                        .single();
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

    private static OffsetDateTime parseObservedAt(String value) {
        // A missing date is allowed only when replaying a receipt from the old pilot.
        if (value == null) return null;
        try {
            return JsonRequests.instant(value);
        } catch (JsonRequests.Invalid invalid) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "INVALID_OPERATION", invalid);
        }
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page changes(UUID account, long cursor, long limit) {
        long watermark =
                jdbc.sql("select revision from siyana.sync_clock where singleton")
                        .query(Long.class)
                        .single();
        if (cursor < 0 || cursor > watermark || limit < 1 || limit > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "INVALID_CURSOR_OR_LIMIT");
        }
        int pageSize = (int) limit;
        List<Change> rows = journal(account, cursor, watermark, pageSize + 1);
        boolean more = rows.size() > pageSize;
        return new Page(
                0,
                rows.subList(0, Math.min(rows.size(), pageSize)),
                more ? rows.get(pageSize - 1).revision() : watermark,
                more);
    }

    private List<Change> journal(UUID account, long cursor, long watermark, int limit) {
        return jdbc.sql(
                        """
                        select r.revision, r.operation_id, r.work_order_id, r.acknowledged_version,
                               r.narrative, r.observed_at, r.received_at
                        from siyana.sync_report r
                        join siyana.sync_work_order w on w.id = r.work_order_id
                        """
                                + SITE_SCOPE
                                + """
                                where r.account_id = :account and w.account_id = :account
                                  and r.revision > :cursor and r.revision <= :watermark
                                order by r.revision limit :limit
                                """)
                .param("account", account)
                .param("cursor", cursor)
                .param("watermark", watermark)
                .param("limit", limit)
                .query((row, index) ->
                        new Change(
                                row.getLong("revision"),
                                row.getObject("operation_id", UUID.class),
                                row.getObject("work_order_id", UUID.class),
                                row.getLong("acknowledged_version"),
                                row.getString("narrative"),
                                row.getObject("observed_at", OffsetDateTime.class),
                                row.getObject("received_at", OffsetDateTime.class)))
                .list();
    }

    private static final int SNAPSHOT_LIMIT = 500;

    public record Bootstrap(
            UUID accountId, List<WorkOrder> workOrders, List<Change> changes, long nextCursor) {
        public Bootstrap {
            workOrders = List.copyOf(workOrders);
            changes = List.copyOf(changes);
        }

        @Override
        public List<WorkOrder> workOrders() {
            return List.copyOf(workOrders);
        }

        @Override
        public List<Change> changes() {
            return List.copyOf(changes);
        }
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Bootstrap bootstrap(UUID account) {
        long watermark =
                jdbc.sql("select revision from siyana.sync_clock where singleton")
                        .query(Long.class)
                        .single();
        var orders = workOrders(account);
        var reports = journal(account, 0, watermark, SNAPSHOT_LIMIT + 1);
        if (orders.size() > SNAPSHOT_LIMIT || reports.size() > SNAPSHOT_LIMIT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "SNAPSHOT_TOO_LARGE");
        }
        return new Bootstrap(account, orders, reports, watermark);
    }

    public record WorkOrder(UUID id, long version, String equipmentName) {}

    // A cancelled OT leaves the technician's list; its notes stay in the journal (ADR-038).
    private List<WorkOrder> workOrders(UUID account) {
        return jdbc.sql(
                        """
                        select w.id, w.version, w.equipment_name from siyana.sync_work_order w
                        """
                                + SITE_SCOPE
                                + """
                                where w.account_id = :account and o.status <> 'CANCELLED'
                                order by w.id limit :limit
                                """)
                .param("account", account)
                .param("limit", SNAPSHOT_LIMIT + 1)
                .query((row, index) ->
                        new WorkOrder(
                                row.getObject("id", UUID.class),
                                row.getLong("version"),
                                row.getString("equipment_name")))
                .list();
    }

    // Each work order carries its own copy of the name, so one id can have several.
    // min() only makes the choice deterministic; it is not the most recent name.
    public List<Equipment> equipment(UUID account) {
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
