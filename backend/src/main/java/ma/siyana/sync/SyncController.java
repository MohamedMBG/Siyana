package ma.siyana.sync;

import java.util.List;
import java.util.UUID;
import ma.siyana.ProblemResponses;
import ma.siyana.identity.SessionService;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class SyncController {
    private final SessionService sessions;
    private final SyncService sync;

    private final MessageSource messages;

    public SyncController(SessionService sessions, SyncService sync, MessageSource messages) {
        this.sessions = sessions;
        this.sync = sync;
        this.messages = messages;
    }

    @GetMapping("/api/v1/sync/bootstrap")
    public SyncService.Bootstrap bootstrap(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth) {
        return sync.bootstrap(account(auth));
    }

    @PostMapping("/api/v1/sync/operations")
    public SyncService.Ack submit(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @RequestBody SyncService.Operation operation) {
        return sync.submit(account(auth), operation);
    }

    @GetMapping("/api/v1/sync/changes")
    public SyncService.Page changes(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @RequestParam(defaultValue = "0") long cursor,
            @RequestParam(defaultValue = "50") int limit) {
        return sync.changes(account(auth), cursor, limit);
    }

    @GetMapping("/api/v1/equipment")
    public List<SyncService.Equipment> equipment(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth) {
        return sync.equipment(account(auth));
    }

    @ExceptionHandler(SessionService.Rejected.class)
    public ProblemDetail unauthorized() {
        return ProblemResponses.problem(messages, HttpStatus.UNAUTHORIZED, "SESSION_REJECTED");
    }

    @ExceptionHandler({
        HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class
    })
    public ProblemDetail invalidRequest() {
        return ProblemResponses.problem(messages, HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ProblemDetail problem(ResponseStatusException error) {
        return ProblemResponses.problem(messages, error.getStatusCode(), error.getReason());
    }

    private UUID account(String header) {
        if (header == null || !header.startsWith("Bearer ")) {
            throw new SessionService.Rejected();
        }
        return sessions.authenticate(header.substring("Bearer ".length()));
    }
}
