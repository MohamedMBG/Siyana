package ma.siyana.workorders;

import java.time.OffsetDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import ma.siyana.JsonRequests;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * DI submission and follow-up by their requesters, decision by the maintenance manager, within the
 * caller's sites. Bodies and parameters are parsed after the role check, so an unauthorised caller
 * learns nothing from their errors.
 */
@RestController
@RequestMapping("/api/v1/intervention-requests")
public class InterventionRequestController {
    private static final int TEXT_LENGTH = 1000;

    // ADMIN and STOREKEEPER submit only through one of these cumulated roles (CDC, section 3).
    private static final Set<Role> REQUESTERS =
            EnumSet.of(Role.MAINTENANCE_MANAGER, Role.TECHNICIAN, Role.OPERATOR);

    private final SessionService sessions;
    private final Accounts accounts;
    private final InterventionRequests requests;
    private final MessageSource messages;

    InterventionRequestController(
            SessionService sessions,
            Accounts accounts,
            InterventionRequests requests,
            MessageSource messages) {
        this.sessions = sessions;
        this.accounts = accounts;
        this.requests = requests;
        this.messages = messages;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public InterventionRequests.InterventionRequest submit(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @RequestBody(required = false) String json) {
        UUID requester = sessions.authorize(auth);
        accounts.requireOneOf(requester, REQUESTERS);
        JsonNode body = JsonRequests.object(json);
        if (body.size() != 5 || !body.path("machineStopped").isBoolean()) {
            throw new JsonRequests.Invalid();
        }
        JsonNode stoppedAt = body.path("stoppedAt");
        OffsetDateTime stopped;
        if (body.path("machineStopped").booleanValue()) {
            stopped = JsonRequests.instant(JsonRequests.text(stoppedAt));
        } else if (stoppedAt.isNull()) {
            stopped = null;
        } else {
            throw new JsonRequests.Invalid();
        }
        return requests.submit(
                requester,
                JsonRequests.uuid(JsonRequests.text(body.path("equipmentId"))),
                JsonRequests.text(body.path("symptom"), TEXT_LENGTH),
                JsonRequests.choice(InterventionRequests.Severity.class, body.path("severity")),
                stopped);
    }

    @GetMapping("/mine")
    public List<InterventionRequests.InterventionRequest> mine(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth) {
        UUID requester = sessions.authorize(auth);
        accounts.requireOneOf(requester, REQUESTERS);
        return requests.mine(requester);
    }

    @GetMapping
    public List<InterventionRequests.InterventionRequest> list(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @RequestParam(required = false) String status) {
        UUID reader = manager(auth);
        if (status == null) {
            throw new JsonRequests.Invalid();
        }
        try {
            return requests.list(reader, InterventionRequests.Status.valueOf(status));
        } catch (IllegalArgumentException unknown) {
            throw new JsonRequests.Invalid();
        }
    }

    /** A requester reads their own DIs; a manager reads every DI of their sites. */
    @GetMapping("/{requestId}")
    public InterventionRequests.InterventionRequest read(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @PathVariable String requestId) {
        UUID reader = sessions.authorize(auth);
        Set<Role> roles = accounts.requireOneOf(reader, REQUESTERS);
        return requests.find(
                reader, JsonRequests.uuid(requestId), roles.contains(Role.MAINTENANCE_MANAGER));
    }

    @PostMapping("/{requestId}/accept")
    public InterventionRequests.InterventionRequest accept(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @PathVariable String requestId,
            @RequestBody(required = false) String json) {
        return decide(auth, requestId, json, InterventionRequests.Status.ACCEPTED);
    }

    @PostMapping("/{requestId}/reject")
    public InterventionRequests.InterventionRequest reject(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @PathVariable String requestId,
            @RequestBody(required = false) String json) {
        return decide(auth, requestId, json, InterventionRequests.Status.REJECTED);
    }

    @ExceptionHandler(InterventionRequests.NotFound.class)
    public ProblemDetail notFound() {
        return ProblemResponses.problem(messages, HttpStatus.NOT_FOUND, "REQUEST_NOT_FOUND");
    }

    @ExceptionHandler(InterventionRequests.AlreadyDecided.class)
    public ProblemDetail alreadyDecided() {
        return ProblemResponses.problem(messages, HttpStatus.CONFLICT, "REQUEST_ALREADY_DECIDED");
    }

    @ExceptionHandler(WorkOrders.EquipmentNotFound.class)
    public ProblemDetail equipmentNotFound() {
        return ProblemResponses.problem(messages, HttpStatus.NOT_FOUND, "EQUIPMENT_NOT_FOUND");
    }

    // Every decision keeps its reason, acceptance included (INT-02, ADR-037).
    private InterventionRequests.InterventionRequest decide(
            String auth, String requestId, String json, InterventionRequests.Status decision) {
        UUID manager = manager(auth);
        UUID id = JsonRequests.uuid(requestId);
        JsonNode body = JsonRequests.object(json);
        if (body.size() != 1) {
            throw new JsonRequests.Invalid();
        }
        return requests.decide(
                manager, id, decision, JsonRequests.text(body.path("reason"), TEXT_LENGTH));
    }

    private UUID manager(String auth) {
        UUID account = sessions.authorize(auth);
        accounts.require(account, Role.MAINTENANCE_MANAGER);
        return account;
    }
}
