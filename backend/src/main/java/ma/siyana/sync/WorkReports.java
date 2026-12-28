package ma.siyana.sync;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Diagnosis and actions of a technician on an OT (INT-06, ADR-042). The report is written only
 * through the synchronisation command and changes only on its current version (CDC section 9.7).
 */
@Service
public class WorkReports {
    private final JdbcClient jdbc;
    private final Clock clock;

    WorkReports(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    record Command(
            UUID deviceId,
            UUID operationId,
            UUID workOrderId,
            Long baseVersion,
            String observedAt,
            String diagnosis,
            String actions) {}

    /** A command refused on the current state, which the answer reports in {@code name}. */
    static final class Conflict extends RuntimeException {
        private static final long serialVersionUID = 1L;
        final String code;
        final String name;
        final transient Object value;

        Conflict(String code, String name, Object value) {
            this.code = code;
            this.name = name;
            this.value = value;
        }
    }

    public record Report(
            UUID technicianId,
            String diagnosis,
            String actions,
            long version,
            OffsetDateTime observedAt,
            OffsetDateTime receivedAt) {}

    private record Applied(
            UUID deviceId,
            UUID workOrderId,
            long baseVersion,
            String diagnosis,
            String actions,
            OffsetDateTime observedAt,
            long revision,
            long acknowledgedVersion) {}

    @Transactional
    SyncService.Ack save(UUID account, Command command) {
        if (command.deviceId() == null
                || command.operationId() == null
                || command.workOrderId() == null
                || command.baseVersion() == null
                || command.baseVersion() < 0
                || (command.diagnosis() == null && command.actions() == null)
                || !optionalText(command.diagnosis())
                || !optionalText(command.actions())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "INVALID_OPERATION");
        }
        OffsetDateTime observedAt = SyncService.parseObservedAt(command.observedAt());
        if (observedAt == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "INVALID_OPERATION");
        }
        // Always take the clock first; every publishing transaction holds it through commit.
        jdbc.sql("select revision from siyana.sync_clock where singleton for update")
                .query(Long.class)
                .single();
        // Only the assigned technician on one of their sites writes. The locks make a concurrent
        // transition, site removal or role removal wait for this commit.
        String status =
                jdbc.sql(
                                """
                                select o.status from siyana.work_orders o
                                join siyana.user_sites s on s.site_id = o.site_id and s.user_id = :account
                                join siyana.user_roles r on r.user_id = :account and r.role = 'TECHNICIAN'
                                where o.id = :order and o.assignee_id = :account
                                for share of o for key share of s, r
                                """)
                        .param("order", command.workOrderId())
                        .param("account", account)
                        .query(String.class)
                        .optional()
                        .orElseThrow(() ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND, "WORK_ORDER_NOT_FOUND"));
        var receipt = receipt(account, command.operationId());
        if (receipt != null) {
            if (!receipt.deviceId().equals(command.deviceId())
                    || !receipt.workOrderId().equals(command.workOrderId())
                    || receipt.baseVersion() != command.baseVersion()
                    || !receipt.observedAt().isEqual(observedAt)
                    || !Objects.equals(receipt.diagnosis(), command.diagnosis())
                    || !Objects.equals(receipt.actions(), command.actions())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "OPERATION_ID_REUSED");
            }
            return new SyncService.Ack(
                    command.operationId(), receipt.revision(), receipt.acknowledgedVersion());
        }
        if (usedByNote(account, command.operationId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "OPERATION_ID_REUSED");
        }
        // Work is reported while the OT is executed; a cancelled OT keeps its report (ADR-002).
        if (!status.equals("IN_PROGRESS") && !status.equals("WAITING_PART")) {
            throw new Conflict("REPORT_NOT_ALLOWED", "currentStatus", status);
        }
        long current =
                jdbc.sql(
                                """
                                select version from siyana.work_reports
                                where work_order_id = :order and technician_id = :account
                                """)
                        .param("order", command.workOrderId())
                        .param("account", account)
                        .query(Long.class)
                        .optional()
                        .orElse(0L);
        if (current != command.baseVersion()) {
            throw new Conflict("VERSION_CONFLICT", "currentVersion", current);
        }
        long revision =
                jdbc.sql(
                                """
                                update siyana.sync_clock set revision = revision + 1 where singleton
                                returning revision
                                """)
                        .query(Long.class)
                        .single();
        long version = current + 1;
        jdbc.sql(
                        """
                        insert into siyana.work_reports (work_order_id, technician_id, diagnosis, actions,
                            version, revision, operation_id, observed_at, received_at)
                        values (:order, :account, :diagnosis, :actions, :version, :revision, :operation,
                            :observed, :received)
                        on conflict (work_order_id, technician_id) do update
                            set diagnosis = excluded.diagnosis, actions = excluded.actions,
                                version = excluded.version, revision = excluded.revision,
                                operation_id = excluded.operation_id,
                                observed_at = excluded.observed_at, received_at = excluded.received_at
                        """)
                .param("order", command.workOrderId())
                .param("account", account)
                .param("diagnosis", command.diagnosis())
                .param("actions", command.actions())
                .param("version", version)
                .param("revision", revision)
                .param("operation", command.operationId())
                .param("observed", observedAt)
                .param(
                        "received",
                        clock.instant().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC))
                .update();
        jdbc.sql(
                        """
                        insert into siyana.work_report_operations (account_id, operation_id, device_id,
                            work_order_id, base_version, diagnosis, actions, observed_at, revision,
                            acknowledged_version)
                        values (:account, :operation, :device, :order, :base, :diagnosis, :actions,
                            :observed, :revision, :version)
                        """)
                .param("account", account)
                .param("operation", command.operationId())
                .param("device", command.deviceId())
                .param("order", command.workOrderId())
                .param("base", command.baseVersion())
                .param("diagnosis", command.diagnosis())
                .param("actions", command.actions())
                .param("observed", observedAt)
                .param("revision", revision)
                .param("version", version)
                .update();
        return new SyncService.Ack(command.operationId(), revision, version);
    }

    /** True when the account already used the identifier for a report command. */
    boolean usedByReport(UUID account, UUID operation) {
        return receipt(account, operation) != null;
    }

    private Applied receipt(UUID account, UUID operation) {
        return jdbc.sql(
                        """
                        select device_id, work_order_id, base_version, diagnosis, actions, observed_at,
                               revision, acknowledged_version
                        from siyana.work_report_operations
                        where account_id = :account and operation_id = :operation
                        """)
                .param("account", account)
                .param("operation", operation)
                .query((row, index) ->
                        new Applied(
                                row.getObject("device_id", UUID.class),
                                row.getObject("work_order_id", UUID.class),
                                row.getLong("base_version"),
                                row.getString("diagnosis"),
                                row.getString("actions"),
                                row.getObject("observed_at", OffsetDateTime.class),
                                row.getLong("revision"),
                                row.getLong("acknowledged_version")))
                .optional()
                .orElse(null);
    }

    private boolean usedByNote(UUID account, UUID operation) {
        return jdbc.sql(
                        """
                        select exists (select 1 from siyana.sync_report
                                       where account_id = :account and operation_id = :operation)
                        """)
                .param("account", account)
                .param("operation", operation)
                .query(Boolean.class)
                .single();
    }

    /**
     * Reads the reports of an OT whose access the caller has already checked, in the caller's
     * transaction so the check and the read share one snapshot.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Report> list(UUID workOrder) {
        return jdbc.sql(
                        """
                        select technician_id, diagnosis, actions, version, observed_at, received_at
                        from siyana.work_reports where work_order_id = :order
                        order by received_at, technician_id
                        """)
                .param("order", workOrder)
                .query((row, index) ->
                        new Report(
                                row.getObject("technician_id", UUID.class),
                                row.getString("diagnosis"),
                                row.getString("actions"),
                                row.getLong("version"),
                                row.getObject("observed_at", OffsetDateTime.class),
                                row.getObject("received_at", OffsetDateTime.class)))
                .list();
    }

    // Same text rule as a note (SyncService): multi-line, at most 4000 characters, stored as typed.
    private static boolean optionalText(String text) {
        return text == null || SyncService.validNarrative(text);
    }
}
