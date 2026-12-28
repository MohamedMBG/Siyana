package ma.siyana.sync;

import java.util.List;
import java.util.UUID;
import ma.siyana.ProblemResponses;
import ma.siyana.identity.Accounts;
import ma.siyana.identity.Role;
import ma.siyana.identity.SessionService;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@RestController
public class SyncController {
    private final SessionService sessions;
    private final Accounts accounts;
    private final SyncService sync;
    private final MessageSource messages;
    private final JsonMapper json;

    SyncController(
            SessionService sessions,
            Accounts accounts,
            SyncService sync,
            MessageSource messages,
            JsonMapper json) {
        this.sessions = sessions;
        this.accounts = accounts;
        this.sync = sync;
        this.messages = messages;
        this.json = json;
    }

    @GetMapping("/api/v1/sync/bootstrap")
    public SyncService.Bootstrap bootstrap(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth) {
        return sync.bootstrap(account(auth));
    }

    @PutMapping("/api/v1/sync/devices/{deviceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void registerDevice(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @PathVariable String deviceId) {
        sync.registerDevice(account(auth), deviceId);
    }

    @PostMapping("/api/v1/sync/operations")
    public SyncService.Ack submit(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @RequestBody(required = false) String request) {
        UUID account = technician(auth);
        JsonNode body = object(request);
        return sync.submit(
                account,
                new SyncService.Operation(
                        uuid(body.path("deviceId")),
                        uuid(body.path("operationId")),
                        uuid(body.path("workOrderId")),
                        version(body.path("baseVersion")),
                        text(body.path("observedAt")),
                        text(body.path("narrative"))));
    }

    @GetMapping("/api/v1/sync/changes")
    public SyncService.Page changes(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) String limit) {
        UUID account = technician(auth);
        return sync.changes(account, number(cursor, 0), number(limit, 50));
    }

    @GetMapping("/api/v1/equipment")
    public List<SyncService.Equipment> equipment(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth) {
        return sync.equipment(account(auth));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ProblemDetail problem(ResponseStatusException error) {
        return ProblemResponses.problem(messages, error.getStatusCode(), error.getReason());
    }

    // The body arrives as text so that an unparsable one is refused only after the role check.
    private JsonNode object(String request) {
        if (request == null) throw unreadableRequest();
        JsonNode body;
        try {
            body = json.readTree(request);
        } catch (JacksonException invalid) {
            throw unreadableRequest();
        }
        if (!body.isObject()) throw unreadableRequest();
        return body;
    }

    private static String text(JsonNode value) {
        if (value.isNull() || value.isMissingNode()) return null;
        String text = value.stringValue(null);
        if (text == null) throw unreadableRequest();
        return text;
    }

    private static UUID uuid(JsonNode value) {
        String text = text(value);
        return text == null ? null : uuid(text);
    }

    private static UUID uuid(String text) {
        try {
            UUID id = UUID.fromString(text);
            if (id.toString().equalsIgnoreCase(text)) return id;
        } catch (IllegalArgumentException invalid) {
            throw unreadableRequest();
        }
        throw unreadableRequest();
    }

    private static Long version(JsonNode value) {
        if (value.isNull() || value.isMissingNode()) return null;
        if (!value.isIntegralNumber() || !value.canConvertToLong()) throw unreadableRequest();
        return value.longValue();
    }

    private static long number(String value, long defaultValue) {
        if (value == null) return defaultValue;
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException invalid) {
            throw unreadableRequest();
        }
    }

    private static ResponseStatusException unreadableRequest() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    // The service re-checks the role inside its transaction; this check only keeps the role
    // refusal ahead of any request input being read.
    private UUID technician(String header) {
        UUID account = account(header);
        accounts.require(account, Role.TECHNICIAN);
        return account;
    }

    private UUID account(String header) {
        return sessions.authorize(header);
    }
}
