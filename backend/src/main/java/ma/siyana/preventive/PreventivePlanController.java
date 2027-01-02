package ma.siyana.preventive;

import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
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
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
class PreventivePlanController {
    static final String PATH = "/api/v1/preventive-plans";
    private final SessionService sessions;
    private final Accounts accounts;
    private final PreventivePlans plans;
    private final PreventiveOccurrences occurrences;
    private final MessageSource messages;

    PreventivePlanController(
            SessionService sessions,
            Accounts accounts,
            PreventivePlans plans,
            PreventiveOccurrences occurrences,
            MessageSource messages) {
        this.sessions = sessions;
        this.accounts = accounts;
        this.plans = plans;
        this.occurrences = occurrences;
        this.messages = messages;
    }

    @PostMapping(PATH)
    ResponseEntity<PreventivePlans.Detail> create(
            @RequestHeader HttpHeaders headers, @RequestBody(required = false) String json) {
        UUID actor = manager(headers);
        var body = JsonRequests.object(json);
        if (body.size() != 4) throw new JsonRequests.Invalid();
        var detail =
                plans.create(
                        actor,
                        JsonRequests.uuid(body.path("equipmentId").stringValue(null)),
                        rule(body));
        return ResponseEntity.created(URI.create(PATH + "/" + detail.plan().id())).body(detail);
    }

    @GetMapping(PATH)
    PreventivePlans.Page list(
            @RequestHeader HttpHeaders headers,
            @RequestParam(required = false) String after,
            @RequestParam(required = false) String limit) {
        UUID actor = manager(headers);
        return plans.list(actor, after == null ? null : JsonRequests.uuid(after), pageLimit(limit));
    }

    @GetMapping("/api/v1/preventive-occurrences")
    PreventiveOccurrences.Page occurrences(
            @RequestHeader HttpHeaders headers,
            @RequestParam(required = false) String workOrderId,
            @RequestParam(required = false) String after,
            @RequestParam(required = false) String limit) {
        return occurrences.list(
                manager(headers),
                JsonRequests.uuid(workOrderId),
                after == null ? null : date(after),
                pageLimit(limit));
    }

    @GetMapping(PATH + "/{planId}")
    PreventivePlans.Detail read(@RequestHeader HttpHeaders headers, @PathVariable String planId) {
        return plans.read(manager(headers), JsonRequests.uuid(planId));
    }

    @PutMapping(PATH + "/{planId}")
    PreventivePlans.Detail edit(
            @RequestHeader HttpHeaders headers,
            @PathVariable String planId,
            @RequestBody(required = false) String json) {
        UUID actor = manager(headers);
        var body = JsonRequests.object(json);
        if (body.size() != 4) throw new JsonRequests.Invalid();
        return plans.edit(actor, JsonRequests.uuid(planId), version(body), rule(body));
    }

    @PostMapping(PATH + "/{planId}/deactivate")
    PreventivePlans.Detail deactivate(
            @RequestHeader HttpHeaders headers,
            @PathVariable String planId,
            @RequestBody(required = false) String json) {
        UUID actor = manager(headers);
        var body = JsonRequests.object(json);
        if (body.size() != 1) throw new JsonRequests.Invalid();
        return plans.deactivate(actor, JsonRequests.uuid(planId), version(body));
    }

    @ExceptionHandler(PreventivePlans.Rejected.class)
    ProblemDetail rejected(PreventivePlans.Rejected error) {
        var problem = ProblemResponses.problem(messages, error.status, error.code);
        if (error.status == HttpStatus.CONFLICT) {
            problem.setProperty("currentVersion", error.currentVersion);
            problem.setProperty("active", error.active);
        }
        return problem;
    }

    private UUID manager(HttpHeaders headers) {
        UUID actor = sessions.authorize(headers.getFirst(HttpHeaders.AUTHORIZATION));
        accounts.require(actor, Role.MAINTENANCE_MANAGER);
        return actor;
    }

    private static long version(JsonNode body) {
        var version = body.path("version");
        if (!version.isIntegralNumber() || !version.canConvertToLong() || version.longValue() < 0) {
            throw new JsonRequests.Invalid();
        }
        return version.longValue();
    }

    private static PreventivePlans.Rule rule(JsonNode body) {
        var frequency = body.path("frequencyDays");
        var checklist = body.path("checklist");
        String anchor = body.path("anchorDate").stringValue("");
        if (!frequency.isIntegralNumber()
                || !frequency.canConvertToInt()
                || frequency.intValue() <= 0
                || !checklist.isArray()
                || checklist.size() > 100) {
            throw new JsonRequests.Invalid();
        }
        var labels = new ArrayList<String>(checklist.size());
        checklist.forEach(item -> labels.add(JsonRequests.text(item, 160)));
        return new PreventivePlans.Rule(frequency.intValue(), date(anchor), List.copyOf(labels));
    }

    private static LocalDate date(String text) {
        if (!text.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) throw new JsonRequests.Invalid();
        try {
            LocalDate date = LocalDate.parse(text);
            if (date.getYear() != 0) return date;
        } catch (DateTimeParseException invalid) {
            throw new JsonRequests.Invalid();
        }
        throw new JsonRequests.Invalid();
    }

    private static int pageLimit(String limit) {
        if (limit == null) return 50;
        if (!limit.matches("[1-9][0-9]?|100")) throw new JsonRequests.Invalid();
        return Integer.parseInt(limit);
    }
}
