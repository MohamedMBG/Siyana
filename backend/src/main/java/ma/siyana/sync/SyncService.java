// Declares that this class belongs to the sync module package.
package ma.siyana.sync;

// Clock lets tests inject a fixed time instead of reading the system time.
import java.time.Clock;
// Date-time with a UTC offset, used for observed and received timestamps.
import java.time.OffsetDateTime;
// Provides ZoneOffset.UTC to stamp the received time in UTC.
import java.time.ZoneOffset;
// Thrown when a string that looks like a date is not a real calendar date.
import java.time.format.DateTimeParseException;
// Provides MICROS to cut timestamps down to PostgreSQL's microsecond precision.
import java.time.temporal.ChronoUnit;
// Ordered collection type returned by the query methods.
import java.util.List;
// Null-safe equality helper used to compare optional observed dates.
import java.util.Objects;
// Identifier type for accounts, devices, operations, work orders and equipment.
import java.util.UUID;
// Compiled regular expression used to check the observed-at format.
import java.util.regex.Pattern;
// HTTP status codes returned to the client on errors.
import org.springframework.http.HttpStatus;
// Fluent Spring JDBC API used to run SQL with named parameters.
import org.springframework.jdbc.core.simple.JdbcClient;
// Marks this class as a Spring-managed service bean.
import org.springframework.stereotype.Service;
// Transaction isolation levels, here REPEATABLE_READ for consistent snapshots.
import org.springframework.transaction.annotation.Isolation;
// Wraps a method in a database transaction.
import org.springframework.transaction.annotation.Transactional;
// Exception that Spring turns into an HTTP error response with a status and reason.
import org.springframework.web.server.ResponseStatusException;

// Registers SyncService as a Spring bean so controllers can inject it.
@Service
// Server side of offline sync: accepts field notes and serves the change journal.
public class SyncService {
    // Strict UTC timestamp format: date, "T", time, optional 1-6 fraction digits, "Z".
    private static final Pattern OBSERVED_AT =
            // Compiles the regular expression once, when the class loads.
            Pattern.compile(
                    // Pattern text; the backslashes escape the dot of the fraction.
                    "[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(\\.[0-9]{1,6})?Z");
    // Database access client, injected by Spring.
    private final JdbcClient jdbc;
    // Time source, injected so tests can control "now".
    private final Clock clock;

    // Constructor injection: Spring passes the JDBC client and the clock.
    public SyncService(JdbcClient jdbc, Clock clock) {
        // Keeps the JDBC client for every query.
        this.jdbc = jdbc;
        // Keeps the clock for stamping received times.
        this.clock = clock;
    }

    // One note a device sends to the server; fields are nullable until validated.
    public record Operation(
            // Device that created the note.
            UUID deviceId,
            // Client-generated id that makes retries idempotent.
            UUID operationId,
            // Work order the note is attached to.
            UUID workOrderId,
            // Work order version the device saw when writing the note.
            Long baseVersion,
            // When the technician observed it, as an ISO-8601 UTC string.
            String observedAt,
            // The note text itself.
            String narrative) {}

    // Receipt returned to the device: its operation, the journal revision, the order version.
    public record Ack(UUID operationId, long revision, long version) {}

    // One journal entry as served to devices that pull changes.
    public record Change(
            // Position of the entry in the global journal.
            long revision,
            // Operation that produced the entry.
            UUID operationId,
            // Work order the entry belongs to.
            UUID workOrderId,
            // Work order version acknowledged when the note was accepted.
            long version,
            // The note text.
            String narrative,
            // When the technician observed it; null for old pilot receipts.
            OffsetDateTime observedAt,
            // When the server accepted it.
            OffsetDateTime receivedAt) {}

    // One page of the change journal.
    public record Page(
            // Wire protocol version; the client checks it before reading the page.
            int protocolVersion, List<Change> changes, long nextCursor, boolean hasMore) {
        // Compact constructor: runs before fields are assigned.
        public Page {
            // Stores an immutable copy so callers cannot change the page afterwards.
            changes = List.copyOf(changes);
        }

        // Overrides the generated accessor to return a defensive copy.
        @Override
        // Accessor for the page's changes.
        public List<Change> changes() {
            // Returns a copy so SpotBugs sees no exposed internal state.
            return List.copyOf(changes);
        }
    }

    // One piece of equipment: its id and display name.
    public record Equipment(UUID id, String name) {}

    // A note already stored, read back to answer a retried operation.
    private record Applied(
            // Device that first sent the operation.
            UUID deviceId,
            // Work order of the stored note.
            UUID workOrderId,
            // Base version of the stored note.
            long baseVersion,
            // Text of the stored note.
            String narrative,
            // Observed time of the stored note; may be null.
            OffsetDateTime observedAt,
            // Journal revision assigned when it was stored.
            long revision,
            // Work order version acknowledged when it was stored.
            long acknowledgedVersion) {}

    // Checks that a note is present, not blank, at most 4000 characters and storable.
    private static boolean validNarrative(String narrative) {
        // A missing note is invalid.
        return narrative != null
                // A note of only whitespace is invalid.
                && !narrative.isBlank()
                // Counts real characters (code points), not UTF-16 units, against the limit.
                && narrative.codePointCount(0, narrative.length()) <= 4000
                // Then inspects every character of the note.
                && narrative
                        // Streams the note as Unicode code points.
                        .codePoints()
                        // Rejects the note if any code point matches the test below.
                        .noneMatch(cp ->
                                // NUL cannot be stored in a PostgreSQL text column.
                                cp == 0
                                        // A lone surrogate is broken UTF-16 and cannot be encoded.
                                        || (cp >= Character.MIN_SURROGATE
                                                // Upper bound of the surrogate range.
                                                && cp <= Character.MAX_SURROGATE));
    }

    // Runs the whole submission in one transaction: all of it commits or none of it.
    @Transactional
    // Accepts one note from a device and returns its receipt.
    public Ack submit(UUID account, Operation operation) {
        // Rejects a missing operation.
        if (operation == null
                // Rejects a missing device id.
                || operation.deviceId() == null
                // Rejects a missing operation id.
                || operation.operationId() == null
                // Rejects a missing work order id.
                || operation.workOrderId() == null
                // Rejects a missing base version.
                || operation.baseVersion() == null
                // Rejects a negative base version.
                || operation.baseVersion() < 0
                // Rejects an invalid note text.
                || !validNarrative(operation.narrative())) {
            // Answers 400 with the INVALID_OPERATION reason.
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "INVALID_OPERATION");
        }
        // Parses the observed time; null means an old pilot receipt without one.
        OffsetDateTime observedAt = parseObservedAt(operation.observedAt());
        // Short name for the work order id, used several times below.
        UUID order = operation.workOrderId();
        // Always take the clock first; every publishing transaction holds it through commit.
        jdbc.sql("select revision from siyana.sync_clock where singleton for update")
                // Reads the result as a Long.
                .query(Long.class)
                // Expects exactly one row; the value itself is not needed, only the lock.
                .single();
        // Current version of the work order, read under a row lock.
        long version =
                // Starts the SQL statement.
                jdbc.sql(
                                // Selects the version of this work order, only if this account
                                // owns it, and locks the row until commit.
                                """
                                select version from siyana.sync_work_order
                                where id = :order and account_id = :account for update
                                """)
                        // Binds :order to the work order id.
                        .param("order", order)
                        // Binds :account to the caller's account id.
                        .param("account", account)
                        // Reads the result as a Long.
                        .query(Long.class)
                        // Returns empty instead of failing when no row matches.
                        .optional()
                        // No row: the order does not exist or belongs to another account.
                        .orElseThrow(() ->
                                // Builds the error thrown when no row matches.
                                new ResponseStatusException(
                                        // Answers 404 WORK_ORDER_NOT_FOUND.
                                        HttpStatus.NOT_FOUND, "WORK_ORDER_NOT_FOUND"));
        // Looks for a note already stored with the same operation id (a retry).
        var existing =
                // Starts the SQL statement.
                jdbc.sql(
                                // Reads every stored field of this account's note with this
                                // operation id, to compare it with the incoming operation.
                                """
                                select device_id, work_order_id, base_version, narrative, observed_at,
                                       revision, acknowledged_version
                                from siyana.sync_report
                                where account_id = :account and operation_id = :operation
                                """)
                        // Binds :account to the caller's account id.
                        .param("account", account)
                        // Binds :operation to the incoming operation id.
                        .param("operation", operation.operationId())
                        // Maps the row, if any, to an Applied record.
                        .query((row, index) ->
                                // Builds the record from the row's columns.
                                new Applied(
                                        // Reads device_id as a UUID.
                                        row.getObject("device_id", UUID.class),
                                        // Reads work_order_id as a UUID.
                                        row.getObject("work_order_id", UUID.class),
                                        // Reads base_version as a long.
                                        row.getLong("base_version"),
                                        // Reads narrative as a String.
                                        row.getString("narrative"),
                                        // Reads observed_at as an OffsetDateTime; null stays null.
                                        row.getObject("observed_at", OffsetDateTime.class),
                                        // Reads revision as a long.
                                        row.getLong("revision"),
                                        // Reads acknowledged_version as a long.
                                        row.getLong("acknowledged_version")))
                        // Returns empty when the operation was never stored.
                        .optional();
        // The operation was already stored: this is a retry.
        if (existing.isPresent()) {
            // Unwraps the stored note.
            var applied = existing.orElseThrow();
            // A different device reused the operation id.
            if (!applied.deviceId().equals(operation.deviceId())
                    // Or the same id now points to another work order.
                    || !applied.workOrderId().equals(order)
                    // Or to another base version.
                    || applied.baseVersion() != operation.baseVersion()
                    // Or to another observed time (null-safe comparison).
                    || !Objects.equals(applied.observedAt(), observedAt)
                    // Or to another note text.
                    || !applied.narrative().equals(operation.narrative())) {
                // Answers 409: the id was reused for a different note.
                throw new ResponseStatusException(HttpStatus.CONFLICT, "OPERATION_ID_REUSED");
            }
            // Identical retry: returns the original receipt without writing again.
            return new Ack(
                    // Same operation id, original revision and original acknowledged version.
                    operation.operationId(), applied.revision(), applied.acknowledgedVersion());
        }
        // A new note must carry an observed time; only pilot replays may omit it.
        if (observedAt == null) {
            // Answers 400 INVALID_OPERATION.
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "INVALID_OPERATION");
        }

        // Next journal revision for the new note.
        long revision =
                // Starts the SQL statement.
                jdbc.sql(
                                // Increments the global revision counter and returns the new
                                // value; the row is already locked above.
                                """
                                update siyana.sync_clock set revision = revision + 1 where singleton
                                returning revision
                                """)
                        // Reads the returned value as a Long.
                        .query(Long.class)
                        // Expects exactly one row.
                        .single();
        // The note row also serves as its journal entry and original receipt.
        jdbc.sql(
                        // Inserts the note with its revision, owner, device, operation, order,
                        // base version, text, observed and received times, and order version.
                        """
                        insert into siyana.sync_report (revision, account_id, device_id, operation_id,
                            work_order_id, base_version, narrative, observed_at, received_at, acknowledged_version)
                        values (:revision, :account, :device, :operation, :order, :base, :narrative,
                            :observed, :received, :version)
                        """)
                // Binds :revision to the new journal revision.
                .param("revision", revision)
                // Binds :account to the caller's account id.
                .param("account", account)
                // Binds :device to the sending device.
                .param("device", operation.deviceId())
                // Binds :operation to the client operation id.
                .param("operation", operation.operationId())
                // Binds :order to the work order id.
                .param("order", order)
                // Binds :base to the version the device saw.
                .param("base", operation.baseVersion())
                // Binds :narrative to the note text.
                .param("narrative", operation.narrative())
                // Binds :observed to the parsed observed time.
                .param("observed", observedAt)
                // Binds :received to the server's current time.
                .param(
                        // Parameter name.
                        "received",
                        // Now, cut to microseconds as PostgreSQL stores it, in UTC.
                        clock.instant().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC))
                // Binds :version to the work order version read above.
                .param("version", version)
                // Runs the insert.
                .update();
        // Returns the receipt for the newly stored note.
        return new Ack(operation.operationId(), revision, version);
    }

    // Parses the observed-at string into a date-time, or rejects it.
    private static OffsetDateTime parseObservedAt(String value) {
        // A missing date is allowed only when replaying a receipt from the old pilot.
        if (value == null) return null;
        // Accepts only the strict UTC format defined by OBSERVED_AT.
        if (OBSERVED_AT.matcher(value).matches()) {
            // The format can still hold an impossible date such as February 30.
            try {
                // Converts the text to an OffsetDateTime.
                return OffsetDateTime.parse(value);
                // Catches an impossible calendar date.
            } catch (DateTimeParseException invalid) {
                // Answers 400 and keeps the parse error as the cause.
                throw new ResponseStatusException(
                        // Status, reason and cause of the error.
                        HttpStatus.BAD_REQUEST, "INVALID_OPERATION", invalid);
            }
        }
        // The text does not match the format: answers 400.
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "INVALID_OPERATION");
    }

    // Read-only transaction with a stable snapshot, so the page matches the watermark.
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    // Returns the account's journal entries after the cursor, at most limit of them.
    public Page changes(UUID account, long cursor, int limit) {
        // Highest revision committed so far; the page will not go past it.
        long watermark =
                // Reads the current global revision without locking.
                jdbc.sql("select revision from siyana.sync_clock where singleton")
                        // Reads the result as a Long.
                        .query(Long.class)
                        // Expects exactly one row.
                        .single();
        // Rejects a negative cursor, a cursor ahead of the server, or a limit outside 1-100.
        if (cursor < 0 || cursor > watermark || limit < 1 || limit > 100) {
            // Answers 400 INVALID_CURSOR_OR_LIMIT.
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "INVALID_CURSOR_OR_LIMIT");
        }
        // Reads one row more than asked, to learn whether another page exists.
        List<Change> rows = journal(account, cursor, watermark, limit + 1);
        // The extra row came back: there is more after this page.
        boolean more = rows.size() > limit;
        // Builds the page.
        return new Page(
                // Protocol version 0.
                0,
                // Drops the extra row, keeping at most limit entries.
                List.copyOf(rows.subList(0, Math.min(rows.size(), limit))),
                // Next cursor: the last returned revision, or the watermark when done.
                more ? rows.get(limit - 1).revision() : watermark,
                // Whether the client should ask for another page.
                more);
    }

    // Reads the account's journal entries between cursor (excluded) and watermark (included).
    private List<Change> journal(UUID account, long cursor, long watermark, int limit) {
        // Starts the SQL statement.
        return jdbc.sql(
                        // Selects the journal columns of each note, joined to its work order so
                        // both rows must belong to the account, within the revision range, in
                        // revision order, capped at limit rows.
                        """
                        select r.revision, r.operation_id, r.work_order_id, r.acknowledged_version,
                               r.narrative, r.observed_at, r.received_at
                        from siyana.sync_report r
                        join siyana.sync_work_order w on w.id = r.work_order_id
                        where r.account_id = :account and w.account_id = :account
                          and r.revision > :cursor and r.revision <= :watermark
                        order by r.revision limit :limit
                        """)
                // Binds :account to the caller's account id.
                .param("account", account)
                // Binds :cursor to the last revision the client already has.
                .param("cursor", cursor)
                // Binds :watermark to the upper revision bound.
                .param("watermark", watermark)
                // Binds :limit to the row cap.
                .param("limit", limit)
                // Maps each row to a Change record.
                .query((row, index) ->
                        // Builds the record from the row's columns.
                        new Change(
                                // Reads revision as a long.
                                row.getLong("revision"),
                                // Reads operation_id as a UUID.
                                row.getObject("operation_id", UUID.class),
                                // Reads work_order_id as a UUID.
                                row.getObject("work_order_id", UUID.class),
                                // Reads acknowledged_version as a long.
                                row.getLong("acknowledged_version"),
                                // Reads narrative as a String.
                                row.getString("narrative"),
                                // Reads observed_at as an OffsetDateTime; may be null.
                                row.getObject("observed_at", OffsetDateTime.class),
                                // Reads received_at as an OffsetDateTime.
                                row.getObject("received_at", OffsetDateTime.class)))
                // Collects all rows into a list.
                .list();
    }

    // Most work orders or journal entries a bootstrap snapshot may hold.
    private static final int SNAPSHOT_LIMIT = 500;

    // First full download for a device: its account, work orders, notes and next cursor.
    public record Bootstrap(
            // Account id, work orders, journal entries and the cursor to pull from next.
            UUID accountId, List<WorkOrder> workOrders, List<Change> changes, long nextCursor) {
        // Compact constructor: runs before fields are assigned.
        public Bootstrap {
            // Stores an immutable copy of the work orders.
            workOrders = List.copyOf(workOrders);
            // Stores an immutable copy of the changes.
            changes = List.copyOf(changes);
        }

        // Overrides the generated accessor to return a defensive copy.
        @Override
        // Accessor for the work orders.
        public List<WorkOrder> workOrders() {
            // Returns a copy so SpotBugs sees no exposed internal state.
            return List.copyOf(workOrders);
        }

        // Overrides the generated accessor to return a defensive copy.
        @Override
        // Accessor for the changes.
        public List<Change> changes() {
            // Returns a copy so SpotBugs sees no exposed internal state.
            return List.copyOf(changes);
        }
    }

    // Read-only transaction with a stable snapshot, so orders, notes and cursor agree.
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    // Returns everything a new device needs before it starts pulling changes.
    public Bootstrap bootstrap(UUID account) {
        // Highest revision committed so far; becomes the device's starting cursor.
        long watermark =
                // Reads the current global revision without locking.
                jdbc.sql("select revision from siyana.sync_clock where singleton")
                        // Reads the result as a Long.
                        .query(Long.class)
                        // Expects exactly one row.
                        .single();
        // Reads up to SNAPSHOT_LIMIT + 1 work orders of the account.
        var orders = workOrders(account);
        // Reads up to SNAPSHOT_LIMIT + 1 journal entries from the start to the watermark.
        var reports = journal(account, 0, watermark, SNAPSHOT_LIMIT + 1);
        // The extra row came back: the snapshot would be cut off.
        if (orders.size() > SNAPSHOT_LIMIT || reports.size() > SNAPSHOT_LIMIT) {
            // Answers 409 rather than sending an incomplete snapshot.
            throw new ResponseStatusException(HttpStatus.CONFLICT, "SNAPSHOT_TOO_LARGE");
        }
        // Returns the full snapshot with the watermark as the next cursor.
        return new Bootstrap(account, orders, reports, watermark);
    }

    // One work order in the snapshot: its id, version and equipment name.
    public record WorkOrder(UUID id, long version, String equipmentName) {}

    // Reads the account's work orders, one more than the snapshot limit.
    private List<WorkOrder> workOrders(UUID account) {
        // Starts the SQL statement.
        return jdbc.sql(
                        // Selects id, version and equipment name of the account's work orders,
                        // in id order, capped at :limit rows.
                        """
                        select id, version, equipment_name from siyana.sync_work_order
                        where account_id = :account order by id limit :limit
                        """)
                // Binds :account to the caller's account id.
                .param("account", account)
                // Binds :limit to one more than the cap, to detect overflow.
                .param("limit", SNAPSHOT_LIMIT + 1)
                // Maps each row to a WorkOrder record.
                .query((row, index) ->
                        // Builds the record from the row's columns.
                        new WorkOrder(
                                // Reads id as a UUID.
                                row.getObject("id", UUID.class),
                                // Reads version as a long.
                                row.getLong("version"),
                                // Reads equipment_name as a String.
                                row.getString("equipment_name")))
                // Collects all rows into a list.
                .list();
    }

    // Lists the distinct equipment that appears on the account's work orders.
    public List<Equipment> equipment(UUID account) {
        // Starts the SQL statement.
        return jdbc.sql(
                        // Selects each distinct equipment id and name of the account's work
                        // orders, sorted by name, then id to keep equal names in stable order.
                        """
                        select equipment_id , min(equipment_name) as equipement_name
                        from siyana.sync_work_order
                        where account_id = :account
                        group by equipment_id
                        order by equipement_name, equipment_id
                        """)
                // Binds :account to the caller's account id.
                .param("account", account)
                // Maps each row to an Equipment record.
                .query((row, index) ->
                        // Builds the record from the row's columns.
                        new Equipment(
                                // Reads equipment_id as a UUID.
                                row.getObject("equipment_id", UUID.class),
                                // Reads equipment_name as a String.
                                row.getString("equipment_name")))
                // Collects all rows into a list.
                .list();
    }
}
