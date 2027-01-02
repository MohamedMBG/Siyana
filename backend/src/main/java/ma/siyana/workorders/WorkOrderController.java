package ma.siyana.workorders;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import ma.siyana.JsonRequests;
import ma.siyana.ProblemResponses;
import ma.siyana.identity.Accounts;
import ma.siyana.identity.Role;
import ma.siyana.identity.SessionService;
import ma.siyana.sync.WorkReports;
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
 * OT within the caller's sites: creation, from an accepted DI or without one, reading and planning
 * by the maintenance manager, and the transitions of CDC section 8 by the manager or the assigned
 * technician.
 */
@RestController
@RequestMapping("/api/v1/work-orders")
public class WorkOrderController {
    private final SessionService sessions;
    private final Accounts accounts;
    private final WorkOrders workOrders;
    private final MessageSource messages;

    WorkOrderController(
            SessionService sessions,
            Accounts accounts,
            WorkOrders workOrders,
            MessageSource messages) {
        this.sessions = sessions;
        this.accounts = accounts;
        this.workOrders = workOrders;
        this.messages = messages;
    }

    // Parsed after the role check, so an unauthorised caller learns nothing from body errors. Only
    // a corrective OT answers a DI (ADR-041).
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WorkOrders.WorkOrder create(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @RequestBody(required = false) String json) {
        UUID author = manager(auth);
        JsonNode body = JsonRequests.object(json);
        JsonNode requestId = body.path("requestId");
        if (body.size() != (requestId.isMissingNode() ? 4 : 5)) {
            throw new JsonRequests.Invalid();
        }
        UUID request = requestId.isMissingNode() ? null : JsonRequests.uuid(text(requestId));
        WorkOrders.Kind kind = JsonRequests.choice(WorkOrders.Kind.class, body.path("kind"));
        if (request != null && kind != WorkOrders.Kind.CORRECTIVE) {
            throw new JsonRequests.Invalid();
        }
        return workOrders.create(
                author,
                JsonRequests.uuid(text(body.path("equipmentId"))),
                request,
                kind,
                JsonRequests.choice(WorkOrders.Priority.class, body.path("priority")),
                JsonRequests.instant(text(body.path("dueAt"))));
    }

    @GetMapping
    public List<WorkOrders.WorkOrder> list(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @RequestParam(required = false) String status) {
        UUID reader = manager(auth);
        if (status == null) {
            throw new JsonRequests.Invalid();
        }
        try {
            return workOrders.list(reader, WorkOrders.Status.valueOf(status));
        } catch (IllegalArgumentException unknown) {
            throw new JsonRequests.Invalid();
        }
    }

    @GetMapping("/{workOrderId}/technicians")
    public List<WorkOrders.Technician> technicians(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @PathVariable String workOrderId) {
        UUID reader = manager(auth);
        return workOrders.technicians(reader, JsonRequests.uuid(workOrderId));
    }

    @GetMapping("/{workOrderId}")
    public WorkOrders.WorkOrder read(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @PathVariable String workOrderId) {
        UUID reader = manager(auth);
        return workOrders.find(reader, JsonRequests.uuid(workOrderId));
    }

    @GetMapping("/{workOrderId}/reports")
    public List<WorkReports.Report> reports(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @PathVariable String workOrderId) {
        UUID reader = manager(auth);
        return workOrders.reports(reader, JsonRequests.uuid(workOrderId));
    }

    @PutMapping("/{workOrderId}/assignment")
    public WorkOrders.WorkOrder assign(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @PathVariable String workOrderId,
            @RequestBody(required = false) String json) {
        UUID manager = manager(auth);
        UUID id = JsonRequests.uuid(workOrderId);
        JsonNode body = JsonRequests.object(json);
        if (body.size() != 3) {
            throw new JsonRequests.Invalid();
        }
        return workOrders.assign(
                manager,
                id,
                JsonRequests.uuid(text(body.path("technicianId"))),
                JsonRequests.instant(text(body.path("plannedAt"))),
                version(body.path("version")));
    }

    // The command fixes the role, so the body is read only after the role check.
    @PostMapping("/{workOrderId}/{command}")
    public WorkOrders.WorkOrder transition(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @PathVariable String workOrderId,
            @PathVariable String command,
            @RequestBody(required = false) String json) {
        UUID actor = sessions.authorize(auth);
        WorkOrders.Action action =
                Arrays.stream(WorkOrders.Action.values())
                        .filter(candidate ->
                                candidate
                                        .name()
                                        .toLowerCase(Locale.ROOT)
                                        .replace('_', '-')
                                        .equals(command))
                        .findFirst()
                        .orElseThrow(JsonRequests.Invalid::new);
        accounts.require(actor, action.role);
        UUID id = JsonRequests.uuid(workOrderId);
        JsonNode body = JsonRequests.object(json);
        String reason = action.needsReason() ? JsonRequests.text(body.path("reason"), 1000) : null;
        if (body.size() != (reason == null ? 1 : 2)) {
            throw new JsonRequests.Invalid();
        }
        return workOrders.transition(actor, id, action, version(body.path("version")), reason);
    }

    @ExceptionHandler(WorkOrders.Conflict.class)
    public ProblemDetail conflict(WorkOrders.Conflict conflict) {
        var problem = ProblemResponses.problem(messages, HttpStatus.CONFLICT, conflict.code);
        problem.setProperty("currentStatus", conflict.status);
        problem.setProperty("currentVersion", conflict.version);
        return problem;
    }

    @ExceptionHandler(WorkOrders.TechnicianNotFound.class)
    public ProblemDetail technicianNotFound() {
        return ProblemResponses.problem(messages, HttpStatus.NOT_FOUND, "TECHNICIAN_NOT_FOUND");
    }

    @ExceptionHandler(WorkOrders.NotFound.class)
    public ProblemDetail notFound() {
        return ProblemResponses.problem(messages, HttpStatus.NOT_FOUND, "WORK_ORDER_NOT_FOUND");
    }

    @ExceptionHandler(InterventionRequests.NotFound.class)
    public ProblemDetail requestNotFound() {
        return ProblemResponses.problem(messages, HttpStatus.NOT_FOUND, "REQUEST_NOT_FOUND");
    }

    @ExceptionHandler(WorkOrders.RequestNotAccepted.class)
    public ProblemDetail requestNotAccepted() {
        return ProblemResponses.problem(messages, HttpStatus.CONFLICT, "REQUEST_NOT_ACCEPTED");
    }

    @ExceptionHandler(WorkOrders.RequestEquipmentMismatch.class)
    public ProblemDetail requestEquipmentMismatch() {
        return ProblemResponses.problem(
                messages, HttpStatus.BAD_REQUEST, "REQUEST_EQUIPMENT_MISMATCH");
    }

    @ExceptionHandler(WorkOrders.EquipmentNotFound.class)
    public ProblemDetail equipmentNotFound() {
        return ProblemResponses.problem(messages, HttpStatus.NOT_FOUND, "EQUIPMENT_NOT_FOUND");
    }

    // ADMIN alone grants no business right (ADR-031).
    private UUID manager(String auth) {
        UUID account = sessions.authorize(auth);
        accounts.require(account, Role.MAINTENANCE_MANAGER);
        return account;
    }

    private static String text(JsonNode node) {
        String value = node.stringValue(null);
        if (value == null) {
            throw new JsonRequests.Invalid();
        }
        return value;
    }

    private static long version(JsonNode node) {
        if (!node.isIntegralNumber() || !node.canConvertToLong() || node.longValue() < 0) {
            throw new JsonRequests.Invalid();
        }
        return node.longValue();
    }
}
