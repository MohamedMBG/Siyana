package ma.siyana.sync;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import ma.siyana.identity.Accounts;
import ma.siyana.identity.Role;
import ma.siyana.workorders.WorkOrderReportAccess;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class WorkTimes {
    private final JdbcClient jdbc;
    private final Clock clock;
    private final Accounts accounts;
    private final WorkOrderReportAccess access;

    WorkTimes(JdbcClient jdbc, Clock clock, Accounts accounts, WorkOrderReportAccess access) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.accounts = accounts;
        this.access = access;
    }

    record Command(
            UUID deviceId,
            UUID operationId,
            UUID workOrderId,
            UUID entryId,
            String observedAt,
            String startedAt,
            Long durationMinutes) {}

    private record Entry(
            UUID deviceId,
            UUID workOrderId,
            UUID entryId,
            OffsetDateTime observedAt,
            OffsetDateTime startedAt,
            int durationMinutes) {}

    private record Receipt(Entry entry, long revision) {}

    @Transactional
    SyncService.Ack save(UUID account, Command command) {
        OffsetDateTime observed = SyncService.parseObservedAt(command.observedAt());
        OffsetDateTime start = SyncService.parseObservedAt(command.startedAt());
        Long minutes = command.durationMinutes();
        if (command.deviceId() == null
                || command.operationId() == null
                || command.workOrderId() == null
                || command.entryId() == null
                || observed == null
                || observed.getYear() < 1
                || start == null
                || start.getYear() < 1
                || minutes == null
                || minutes < 0
                || minutes > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "INVALID_OPERATION");
        }
        var entry =
                new Entry(
                        command.deviceId(),
                        command.workOrderId(),
                        command.entryId(),
                        observed,
                        start,
                        minutes.intValue());
        SyncService.lockJournal(jdbc);
        String status = access.lockAssignedStatus(account, entry.workOrderId());
        accounts.requireLocked(account, Role.TECHNICIAN);
        var receipt = receipt(account, command.operationId());
        if (receipt != null) {
            if (!receipt.entry().equals(entry)) {
                throw conflict("OPERATION_ID_REUSED");
            }
            return new SyncService.Ack(command.operationId(), receipt.revision(), 1);
        }
        if (SyncService.operationAlreadyUsed(jdbc, account, command.operationId())) {
            throw conflict("OPERATION_ID_REUSED");
        }
        WorkReports.requireActive(status);
        if (jdbc.sql(
                        """
                        select exists (select 1 from siyana.work_time_entries
                                       where account_id = :account and entry_id = :entry)
                        """)
                .param("account", account)
                .param("entry", entry.entryId())
                .query(Boolean.class)
                .single()) {
            throw conflict("TIME_ENTRY_ID_REUSED");
        }
        var end = start.plusMinutes(minutes);
        // The journal lock serializes this check with inserts on every OT of the technician.
        if (minutes > 0
                && jdbc.sql(
                                """
                                select exists (select 1 from siyana.work_time_entries
                                  where account_id = :account and duration_minutes > 0
                                    and started_at < :end and ended_at > :start)
                                """)
                        .param("account", account)
                        .param("end", end)
                        .param("start", start)
                        .query(Boolean.class)
                        .single()) {
            throw conflict("TIME_ENTRY_OVERLAP");
        }
        long revision = SyncService.nextRevision(jdbc);
        jdbc.sql(
                        """
                        insert into siyana.work_time_entries
                          (account_id, entry_id, work_order_id, operation_id, device_id,
                           started_at, ended_at, duration_minutes, observed_at, received_at, revision)
                        values (:account, :entry, :order, :operation, :device,
                                :start, :end, :minutes, :observed, :received, :revision)
                        """)
                .param("account", account)
                .param("entry", entry.entryId())
                .param("order", entry.workOrderId())
                .param("operation", command.operationId())
                .param("device", entry.deviceId())
                .param("start", start)
                .param("end", end)
                .param("minutes", entry.durationMinutes())
                .param("observed", observed)
                .param(
                        "received",
                        clock.instant().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC))
                .param("revision", revision)
                .update();
        return new SyncService.Ack(command.operationId(), revision, 1);
    }

    private Receipt receipt(UUID account, UUID operation) {
        return jdbc.sql(
                        """
                        select device_id, work_order_id, entry_id, observed_at, started_at,
                               duration_minutes, revision
                        from siyana.work_time_entries
                        where account_id = :account and operation_id = :operation
                        """)
                .param("account", account)
                .param("operation", operation)
                .query((row, index) ->
                        new Receipt(
                                new Entry(
                                        row.getObject("device_id", UUID.class),
                                        row.getObject("work_order_id", UUID.class),
                                        row.getObject("entry_id", UUID.class),
                                        row.getObject("observed_at", OffsetDateTime.class),
                                        row.getObject("started_at", OffsetDateTime.class),
                                        row.getInt("duration_minutes")),
                                row.getLong("revision")))
                .optional()
                .orElse(null);
    }

    private static ResponseStatusException conflict(String code) {
        return new ResponseStatusException(HttpStatus.CONFLICT, code);
    }
}
