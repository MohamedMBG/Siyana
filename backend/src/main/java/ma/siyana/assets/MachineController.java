package ma.siyana.assets;

import java.util.List;
import java.util.Map;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * Machine records (EQ-01) within the caller's sites. The maintenance manager creates and updates
 * them; every other role reads them, the operator through the minimal read (CDC, section 3).
 */
@RestController
@RequestMapping("/api/v1/machines")
public class MachineController {
    private static final Set<String> FIELDS =
            Set.of("code", "name", "model", "serialNumber", "criticality", "state", "location");

    private final SessionService sessions;
    private final Accounts accounts;
    private final Machines machines;
    private final MessageSource messages;

    MachineController(
            SessionService sessions, Accounts accounts, Machines machines, MessageSource messages) {
        this.sessions = sessions;
        this.accounts = accounts;
        this.machines = machines;
        this.messages = messages;
    }

    // Bodies are parsed after the role check, so an unauthorised caller learns nothing from body
    // errors.
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Machines.Machine create(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @RequestBody(required = false) String json) {
        UUID author = manager(auth);
        JsonNode body = JsonRequests.object(json);
        UUID line = JsonRequests.uuid(body.path("lineId").stringValue(null));
        return machines.create(author, line, fields(body, "lineId"));
    }

    @PutMapping("/{machineId}")
    public Machines.Machine update(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @PathVariable String machineId,
            @RequestBody(required = false) String json) {
        UUID author = manager(auth);
        UUID id = JsonRequests.uuid(machineId);
        JsonNode body = JsonRequests.object(json);
        JsonNode version = body.path("version");
        if (!version.isIntegralNumber() || !version.canConvertToLong() || version.longValue() < 0) {
            throw new JsonRequests.Invalid();
        }
        return machines.update(author, id, fields(body, "version"), version.longValue());
    }

    @GetMapping("/{machineId}")
    public Object read(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @PathVariable String machineId) {
        UUID reader = sessions.authorize(auth);
        boolean minimal = minimalReader(reader);
        Machines.Machine machine = machines.find(reader, JsonRequests.uuid(machineId));
        return minimal ? new Machines.Summary(machine) : machine;
    }

    @GetMapping
    public List<?> list(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @RequestParam(required = false) String siteId,
            @RequestParam(required = false) String lineId) {
        UUID reader = sessions.authorize(auth);
        boolean minimal = minimalReader(reader);
        var list =
                machines.list(
                        reader,
                        siteId == null ? null : JsonRequests.uuid(siteId),
                        lineId == null ? null : JsonRequests.uuid(lineId));
        return minimal ? list.stream().map(Machines.Summary::new).toList() : list;
    }

    @ExceptionHandler(Machines.NotFound.class)
    public ProblemDetail notFound() {
        return problem(HttpStatus.NOT_FOUND, "EQUIPMENT_NOT_FOUND");
    }

    @ExceptionHandler(Machines.LineNotFound.class)
    public ProblemDetail lineNotFound() {
        return problem(HttpStatus.NOT_FOUND, "LINE_NOT_FOUND");
    }

    @ExceptionHandler(Machines.CodeTaken.class)
    public ProblemDetail codeTaken() {
        return problem(HttpStatus.CONFLICT, "EQUIPMENT_CODE_TAKEN");
    }

    @ExceptionHandler(Machines.VersionConflict.class)
    public ProblemDetail versionConflict(Machines.VersionConflict conflict) {
        ProblemDetail problem = problem(HttpStatus.CONFLICT, "VERSION_CONFLICT");
        problem.setProperty("currentVersion", conflict.current());
        return problem;
    }

    // ADMIN alone grants no business right (ADR-031).
    private UUID manager(String auth) {
        UUID account = sessions.authorize(auth);
        accounts.require(account, Role.MAINTENANCE_MANAGER);
        return account;
    }

    // Every role reads machines; an operator without another role gets the minimal read.
    private boolean minimalReader(UUID account) {
        return accounts.requireAnyRole(account).equals(Set.of(Role.OPERATOR));
    }

    private ProblemDetail problem(HttpStatus status, String code) {
        return ProblemResponses.problem(messages, status, code);
    }

    /** Model and serial number may be absent or null; any key other than the known ones fails. */
    private static Machines.Fields fields(JsonNode body, String extra) {
        for (Map.Entry<String, JsonNode> property : body.properties()) {
            if (!FIELDS.contains(property.getKey()) && !property.getKey().equals(extra)) {
                throw new JsonRequests.Invalid();
            }
        }
        return new Machines.Fields(
                JsonRequests.text(body.path("code"), 32),
                JsonRequests.text(body.path("name"), 160),
                optional(body.path("model"), 160),
                optional(body.path("serialNumber"), 64),
                JsonRequests.choice(Machines.Criticality.class, body.path("criticality")),
                JsonRequests.choice(Machines.State.class, body.path("state")),
                JsonRequests.text(body.path("location"), 160));
    }

    private static String optional(JsonNode node, int maxLength) {
        return node.isMissingNode() || node.isNull() ? null : JsonRequests.text(node, maxLength);
    }
}
