package ma.siyana.workorders;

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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** Creation, reading and planning of OT by the maintenance manager, within the caller's sites. */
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

    // Parsed after the role check, so an unauthorised caller learns nothing from body errors.
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WorkOrders.WorkOrder create(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @RequestBody(required = false) String json) {
        UUID author = manager(auth);
        JsonNode body = JsonRequests.object(json);
        if (body.size() != 4) {
            throw new JsonRequests.Invalid();
        }
        return workOrders.create(
                author,
                JsonRequests.uuid(text(body.path("equipmentId"))),
                choice(WorkOrders.Kind.class, body.path("kind")),
                choice(WorkOrders.Priority.class, body.path("priority")),
                JsonRequests.instant(text(body.path("dueAt"))));
    }

    @GetMapping("/{workOrderId}")
    public WorkOrders.WorkOrder read(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @PathVariable String workOrderId) {
        UUID reader = manager(auth);
        return workOrders.find(reader, JsonRequests.uuid(workOrderId));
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

    @ExceptionHandler(WorkOrders.StaleVersion.class)
    public ProblemDetail staleVersion(WorkOrders.StaleVersion stale) {
        var problem = ProblemResponses.problem(messages, HttpStatus.CONFLICT, "VERSION_CONFLICT");
        problem.setProperty("currentStatus", stale.status);
        problem.setProperty("currentVersion", stale.version);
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

    private static <E extends Enum<E>> E choice(Class<E> type, JsonNode node) {
        try {
            return Enum.valueOf(type, text(node));
        } catch (IllegalArgumentException unknown) {
            throw new JsonRequests.Invalid();
        }
    }
}
