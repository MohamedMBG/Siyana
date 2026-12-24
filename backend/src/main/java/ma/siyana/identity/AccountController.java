package ma.siyana.identity;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import ma.siyana.ProblemResponses;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@RestController
@RequestMapping("/api/v1/admin/accounts")
public class AccountController {
    private static final JsonMapper STRICT_JSON =
            JsonMapper.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build();
    private final SessionService sessions;
    private final Accounts accounts;
    private final MessageSource messages;

    public AccountController(SessionService sessions, Accounts accounts, MessageSource messages) {
        this.sessions = sessions;
        this.accounts = accounts;
        this.messages = messages;
    }

    private static final class InvalidRequest extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    @GetMapping
    public List<Accounts.Account> list(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth) {
        administrator(auth);
        return accounts.list();
    }

    @PutMapping("/{accountId}/roles")
    public Accounts.Account assignRoles(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @PathVariable String accountId,
            @RequestBody String json) {
        administrator(auth);
        UUID account = uuid(accountId);
        JsonNode body = parse(json);
        JsonNode names = body.path("roles");
        if (!body.isObject() || body.size() != 1 || !names.isArray()) {
            throw new InvalidRequest();
        }
        var roles = EnumSet.noneOf(Role.class);
        for (JsonNode name : names) {
            roles.add(role(name.stringValue(null)));
        }
        return accounts.assignRoles(account, roles);
    }

    @PutMapping("/{accountId}/sites")
    public Accounts.Account assignSites(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @PathVariable String accountId,
            @RequestBody String json) {
        administrator(auth);
        UUID account = uuid(accountId);
        JsonNode body = parse(json);
        JsonNode ids = body.path("siteIds");
        if (!body.isObject() || body.size() != 1 || !ids.isArray()) {
            throw new InvalidRequest();
        }
        var sites = new HashSet<UUID>();
        for (JsonNode id : ids) {
            String text = id.stringValue(null);
            if (text == null) {
                throw new InvalidRequest();
            }
            sites.add(uuid(text));
        }
        return accounts.assignSites(account, sites);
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

    @ExceptionHandler(Accounts.NotFound.class)
    public ProblemDetail notFound() {
        return problem(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND");
    }

    @ExceptionHandler(Accounts.UnknownSite.class)
    public ProblemDetail unknownSite() {
        return problem(HttpStatus.NOT_FOUND, "SITE_NOT_FOUND");
    }

    @ExceptionHandler(Accounts.LastAdministrator.class)
    public ProblemDetail lastAdministrator() {
        return problem(HttpStatus.CONFLICT, "LAST_ADMINISTRATOR");
    }

    private void administrator(String auth) {
        accounts.require(sessions.authorize(auth), Role.ADMIN);
    }

    private ProblemDetail problem(HttpStatus status, String code) {
        return ProblemResponses.problem(messages, status, code);
    }

    // Parsed after the role check, so an unauthorised caller learns nothing from body errors.
    private static JsonNode parse(String json) {
        try {
            return STRICT_JSON.readTree(json);
        } catch (JacksonException invalid) {
            throw new InvalidRequest();
        }
    }

    private static Role role(String name) {
        if (name != null) {
            for (Role role : Role.values()) {
                if (role.name().equals(name)) return role;
            }
        }
        throw new InvalidRequest();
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
