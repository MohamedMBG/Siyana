package ma.siyana.assets;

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
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@RestController
@RequestMapping("/api/v1/admin/sites")
public class SiteController {
    private static final JsonMapper STRICT_JSON =
            JsonMapper.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build();
    private static final int CODE_LENGTH = 32;
    private static final int NAME_LENGTH = 160;

    private final SessionService sessions;
    private final Accounts accounts;
    private final Sites sites;
    private final MessageSource messages;

    SiteController(
            SessionService sessions, Accounts accounts, Sites sites, MessageSource messages) {
        this.sessions = sessions;
        this.accounts = accounts;
        this.sites = sites;
        this.messages = messages;
    }

    private static final class InvalidRequest extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    private record Input(String code, String name) {}

    @GetMapping
    public List<Sites.Site> list(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth) {
        administrator(auth);
        return sites.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Sites.Site createSite(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @RequestBody String json) {
        administrator(auth);
        Input input = input(json);
        return sites.create(input.code(), input.name());
    }

    @PostMapping("/{siteId}/lines")
    @ResponseStatus(HttpStatus.CREATED)
    public Sites.CreatedLine createLine(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @PathVariable String siteId,
            @RequestBody String json) {
        administrator(auth);
        UUID site = uuid(siteId);
        Input input = input(json);
        return sites.createLine(site, input.code(), input.name());
    }

    @ExceptionHandler(SessionService.Rejected.class)
    public ResponseEntity<ProblemDetail> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.WWW_AUTHENTICATE, "Bearer realm=\"siyana\"")
                .body(problem(HttpStatus.UNAUTHORIZED, "SESSION_REJECTED"));
    }

    @ExceptionHandler(Accounts.Forbidden.class)
    public ProblemDetail forbidden() {
        return problem(HttpStatus.FORBIDDEN, "ACCESS_DENIED");
    }

    @ExceptionHandler({InvalidRequest.class, HttpMessageNotReadableException.class})
    public ProblemDetail invalidRequest() {
        return problem(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    @ExceptionHandler(Sites.NotFound.class)
    public ProblemDetail notFound() {
        return problem(HttpStatus.NOT_FOUND, "SITE_NOT_FOUND");
    }

    @ExceptionHandler(Sites.SiteCodeTaken.class)
    public ProblemDetail siteCodeTaken() {
        return problem(HttpStatus.CONFLICT, "SITE_CODE_TAKEN");
    }

    @ExceptionHandler(Sites.LineCodeTaken.class)
    public ProblemDetail lineCodeTaken() {
        return problem(HttpStatus.CONFLICT, "LINE_CODE_TAKEN");
    }

    private void administrator(String auth) {
        accounts.require(sessions.authorize(auth), Role.ADMIN);
    }

    private ProblemDetail problem(HttpStatus status, String code) {
        return ProblemResponses.problem(messages, status, code);
    }

    // Parsed after the role check, so an unauthorised caller learns nothing from body errors.
    private static Input input(String json) {
        JsonNode body;
        try {
            body = STRICT_JSON.readTree(json);
        } catch (JacksonException invalid) {
            throw new InvalidRequest();
        }
        if (!body.isObject() || body.size() != 2) {
            throw new InvalidRequest();
        }
        return new Input(
                text(body.path("code"), CODE_LENGTH), text(body.path("name"), NAME_LENGTH));
    }

    private static String text(JsonNode node, int maxLength) {
        String value = node.stringValue(null);
        if (value == null) {
            throw new InvalidRequest();
        }
        value = value.strip();
        int length = value.codePointCount(0, value.length());
        if (length == 0
                || length > maxLength
                || value.codePoints().anyMatch(Character::isISOControl)) {
            throw new InvalidRequest();
        }
        return value;
    }

    private static UUID uuid(String text) {
        try {
            UUID id = UUID.fromString(text);
            if (id.toString().equalsIgnoreCase(text)) return id;
        } catch (IllegalArgumentException invalid) {
            throw new InvalidRequest();
        }
        throw new InvalidRequest();
    }
}
