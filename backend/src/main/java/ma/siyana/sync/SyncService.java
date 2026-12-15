package ma.siyana.sync;

import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SyncService {
    private final JdbcClient jdbc;

    public SyncService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record Operation(
            UUID deviceId,
            UUID operationId,
            UUID workOrderId,
            Long baseVersion,
            String narrative) {}

    public record Ack(UUID operationId, long revision, long version) {}

    public record Change(
            long revision, UUID operationId, UUID workOrderId, long version, String narrative) {}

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
            UUID deviceId, UUID workOrderId, long baseVersion, String narrative, long revision) {}

    @Transactional
    public Ack submit(UUID account, Operation operation) {
        if (operation == null
                || operation.deviceId() == null
                || operation.operationId() == null
                || operation.workOrderId() == null
                || operation.baseVersion() == null
                || operation.baseVersion() < 0
                || operation.narrative() == null
                || operation.narrative().isBlank()
                || operation.narrative().length() > 4000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "INVALID_OPERATION");
        }
        UUID order = operation.workOrderId();
        // Always take the clock first; every publishing transaction holds it through commit.
        jdbc.sql("select revision from siyana.sync_clock where singleton for update")
                .query(Long.class)
                .single();
        long version =
                jdbc.sql(
                                """
                                select version from siyana.sync_work_order
                                where id = :order and account_id = :account for update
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
                                select device_id, work_order_id, base_version, narrative, revision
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
                                        row.getLong("revision")))
                        .optional();
        if (existing.isPresent()) {
            var applied = existing.orElseThrow();
            if (!applied.deviceId().equals(operation.deviceId())
                    || !applied.workOrderId().equals(order)
                    || applied.baseVersion() != operation.baseVersion()
                    || !applied.narrative().equals(operation.narrative())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "OPERATION_ID_REUSED");
            }
            return new Ack(operation.operationId(), applied.revision(), applied.baseVersion() + 1);
        }
        if (version != operation.baseVersion()) {
            var conflict = new ResponseStatusException(HttpStatus.CONFLICT, "VERSION_CONFLICT");
            conflict.getBody().setProperty("currentVersion", version);
            throw conflict;
        }

        long revision =
                jdbc.sql(
                                """
                                update siyana.sync_clock set revision = revision + 1 where singleton
                                returning revision
                                """)
                        .query(Long.class)
                        .single();
        jdbc.sql("update siyana.sync_work_order set version = version + 1 where id = :order")
                .param("order", order)
                .update();
        jdbc.sql(
                        """
                        insert into siyana.sync_report
                        (revision, account_id, device_id, operation_id, work_order_id, base_version, narrative)
                        values (:revision, :account, :device, :operation, :order, :base, :narrative)
                        """)
                .param("revision", revision)
                .param("account", account)
                .param("device", operation.deviceId())
                .param("operation", operation.operationId())
                .param("order", order)
                .param("base", version)
                .param("narrative", operation.narrative())
                .update();
        return new Ack(operation.operationId(), revision, version + 1);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page changes(UUID account, long cursor, int limit) {
        long watermark =
                jdbc.sql("select revision from siyana.sync_clock where singleton")
                        .query(Long.class)
                        .single();
        if (cursor < 0 || cursor > watermark || limit < 1 || limit > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "INVALID_CURSOR_OR_LIMIT");
        }
        List<Change> rows = journal(account, cursor, watermark, limit + 1);
        boolean more = rows.size() > limit;
        return new Page(
                0,
                List.copyOf(rows.subList(0, Math.min(rows.size(), limit))),
                more ? rows.get(limit - 1).revision() : watermark,
                more);
    }

    private List<Change> journal(UUID account, long cursor, long watermark, int limit) {
        return jdbc.sql(
                        """
                        select r.revision, r.operation_id, r.work_order_id, r.base_version, r.narrative
                        from siyana.sync_report r
                        join siyana.sync_work_order w on w.id = r.work_order_id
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
                                row.getLong("base_version") + 1,
                                row.getString("narrative")))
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

    private List<WorkOrder> workOrders(UUID account) {
        return jdbc.sql(
                        """
                        select id, version, equipment_name from siyana.sync_work_order
                        where account_id = :account order by id limit :limit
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

    public List<Equipment> equipment(UUID account) {
        return jdbc.sql(
                        """
                        select distinct equipment_id, equipment_name from siyana.sync_work_order
                        where account_id = :account order by equipment_name, equipment_id
                        """)
                .param("account", account)
                .query((row, index) ->
                        new Equipment(
                                row.getObject("equipment_id", UUID.class),
                                row.getString("equipment_name")))
                .list();
    }
}
