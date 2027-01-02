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
public class InterventionRequestController {
    private static final String REQUESTS = "/api/v1/intervention-requests";
    private static final int TEXT_LENGTH = 1000;

    // ADMIN and STOREKEEPER submit only through one of these cumulated roles (CDC, section 3).
    private static final Set<Role> REQUESTERS =
            EnumSet.of(Role.MAINTENANCE_MANAGER, Role.TECHNICIAN, Role.OPERATOR);

    private final SessionService sessions;
    private final Accounts accounts;
    private final InterventionRequests requests;
    private final FailureEpisodes episodes;
    private final MessageSource messages;

    InterventionRequestController(
            SessionService sessions,
            Accounts accounts,
            InterventionRequests requests,
            FailureEpisodes episodes,
            MessageSource messages) {
        this.sessions = sessions;
        this.accounts = accounts;
        this.requests = requests;
        this.episodes = episodes;
        this.messages = messages;
    }

    @PostMapping(REQUESTS)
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
            stopped = JsonRequests.instant(stoppedAt.stringValue(null));
        } else if (stoppedAt.isNull()) {
            stopped = null;
        } else {
            throw new JsonRequests.Invalid();
        }
        return requests.submit(
                requester,
                JsonRequests.uuid(body.path("equipmentId").stringValue(null)),
                JsonRequests.text(body.path("symptom"), TEXT_LENGTH),
                JsonRequests.choice(InterventionRequests.Severity.class, body.path("severity")),
                stopped);
    }

    @GetMapping(REQUESTS + "/mine")
    public List<InterventionRequests.InterventionRequest> mine(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth) {
        UUID requester = sessions.authorize(auth);
        accounts.requireOneOf(requester, REQUESTERS);
        return requests.mine(requester);
    }

    @GetMapping(REQUESTS)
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
    @GetMapping(REQUESTS + "/{requestId}")
    public InterventionRequests.InterventionRequest read(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @PathVariable String requestId) {
        UUID reader = sessions.authorize(auth);
        Set<Role> roles = accounts.requireOneOf(reader, REQUESTERS);
        return requests.find(
                reader, JsonRequests.uuid(requestId), roles.contains(Role.MAINTENANCE_MANAGER));
    }

    @PostMapping(REQUESTS + "/{requestId}/accept")
    public InterventionRequests.InterventionRequest accept(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @PathVariable String requestId,
            @RequestBody(required = false) String json) {
        return decide(auth, requestId, json, InterventionRequests.Status.ACCEPTED);
    }

    @PostMapping(REQUESTS + "/{requestId}/reject")
    public InterventionRequests.InterventionRequest reject(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @PathVariable String requestId,
            @RequestBody(required = false) String json) {
        return decide(auth, requestId, json, InterventionRequests.Status.REJECTED);
    }

    @GetMapping("/api/v1/failure-episodes")
    public FailureEpisodes.Page episodes(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @RequestParam(required = false) String equipmentId,
            @RequestParam(required = false) String after,
            @RequestParam(required = false) String limit) {
        UUID reader = manager(auth);
        if (limit != null && !limit.matches("[1-9][0-9]?|100")) throw new JsonRequests.Invalid();
        return episodes.list(
                reader,
                JsonRequests.uuid(equipmentId),
                after == null ? null : JsonRequests.uuid(after),
                limit == null ? 50 : Integer.parseInt(limit));
    }

    @GetMapping("/api/v1/failure-episodes/{episodeId}")
    public FailureEpisodes.Episode episode(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @PathVariable String episodeId) {
        return episodes.read(manager(auth), JsonRequests.uuid(episodeId));
    }

    @ExceptionHandler(FailureEpisodes.Rejected.class)
    public ProblemDetail episodeRefused(FailureEpisodes.Rejected failure) {
        return ProblemResponses.problem(messages, failure.status, failure.code);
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
        String reason = JsonRequests.text(body.path("reason"), TEXT_LENGTH);
        if (decision == InterventionRequests.Status.REJECTED && body.size() != 1) {
            throw new JsonRequests.Invalid();
        }
        return requests.decide(manager, id, decision, reason, episodeChoice(body));
    }

    private static FailureEpisodes.Choice episodeChoice(JsonNode body) {
        if (body.size() == 1) return null;
        if (body.size() == 2 && body.has("failureEpisodeId")) {
            return new FailureEpisodes.Choice(
                    JsonRequests.uuid(body.path("failureEpisodeId").stringValue(null)), null, null);
        }
        boolean hasReason = body.has("startReason");
        if (body.has("startedAt") && body.size() == (hasReason ? 3 : 2)) {
            return new FailureEpisodes.Choice(
                    null,
                    JsonRequests.instant(body.path("startedAt").stringValue(null)),
                    hasReason ? JsonRequests.text(body.path("startReason"), TEXT_LENGTH) : null);
        }
        throw new JsonRequests.Invalid();
    }

    private UUID manager(String auth) {
        UUID account = sessions.authorize(auth);
        accounts.require(account, Role.MAINTENANCE_MANAGER);
        return account;
    }
}
