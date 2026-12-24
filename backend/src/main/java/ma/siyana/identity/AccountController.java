package ma.siyana.identity;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import ma.siyana.JsonRequests;
import ma.siyana.ProblemResponses;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/v1/admin/accounts")
public class AccountController {
    private final SessionService sessions;
    private final Accounts accounts;
    private final MessageSource messages;

    public AccountController(SessionService sessions, Accounts accounts, MessageSource messages) {
        this.sessions = sessions;
        this.accounts = accounts;
        this.messages = messages;
    }

    @GetMapping
    public List<Accounts.Account> list(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth) {
        administrator(auth);
        return accounts.list();
    }

    record Reset(String temporaryPassword) {}

    // Bodies are parsed after the role check, so an unauthorised caller learns nothing from body
    // errors. Temporary passwords are returned once and must not be cached.
    @PostMapping
    public ResponseEntity<Accounts.Created> create(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @RequestBody(required = false) String json) {
        UUID actor = administrator(auth);
        JsonNode body = JsonRequests.object(json);
        String email = SessionService.normalizedEmail(body.path("email").stringValue(null));
        if (body.size() != 1 || email == null) {
            throw new JsonRequests.Invalid();
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(accounts.create(actor, email));
    }

    @PostMapping("/{accountId}/password-reset")
    public ResponseEntity<Reset> resetPassword(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @PathVariable String accountId) {
        UUID actor = administrator(auth);
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(new Reset(accounts.resetPassword(actor, JsonRequests.uuid(accountId))));
    }

    @PutMapping("/{accountId}/roles")
    public Accounts.Account assignRoles(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @PathVariable String accountId,
            @RequestBody(required = false) String json) {
        UUID actor = administrator(auth);
        UUID account = JsonRequests.uuid(accountId);
        JsonNode body = JsonRequests.object(json);
        JsonNode names = body.path("roles");
        if (body.size() != 1 || !names.isArray()) {
            throw new JsonRequests.Invalid();
        }
        var roles = EnumSet.noneOf(Role.class);
        for (JsonNode name : names) {
            roles.add(role(name.stringValue(null)));
        }
        return accounts.assignRoles(actor, account, roles);
    }

    @PutMapping("/{accountId}/sites")
    public Accounts.Account assignSites(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @PathVariable String accountId,
            @RequestBody(required = false) String json) {
        UUID actor = administrator(auth);
        UUID account = JsonRequests.uuid(accountId);
        JsonNode body = JsonRequests.object(json);
        JsonNode ids = body.path("siteIds");
        if (body.size() != 1 || !ids.isArray()) {
            throw new JsonRequests.Invalid();
        }
        var sites = new HashSet<UUID>();
        for (JsonNode id : ids) {
            String text = id.stringValue(null);
            if (text == null) {
                throw new JsonRequests.Invalid();
            }
            sites.add(JsonRequests.uuid(text));
        }
        return accounts.assignSites(actor, account, sites);
    }

    @ExceptionHandler(Accounts.NotFound.class)
    public ProblemDetail notFound() {
        return problem(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND");
    }

    @ExceptionHandler(Accounts.UnknownSite.class)
    public ProblemDetail unknownSite() {
        return problem(HttpStatus.NOT_FOUND, "SITE_NOT_FOUND");
    }

    @ExceptionHandler(Accounts.EmailTaken.class)
    public ProblemDetail emailTaken() {
        return problem(HttpStatus.CONFLICT, "EMAIL_TAKEN");
    }

    @ExceptionHandler(Accounts.LastAdministrator.class)
    public ProblemDetail lastAdministrator() {
        return problem(HttpStatus.CONFLICT, "LAST_ADMINISTRATOR");
    }

    private UUID administrator(String auth) {
        UUID actor = sessions.authorize(auth);
        accounts.require(actor, Role.ADMIN);
        return actor;
    }

    private ProblemDetail problem(HttpStatus status, String code) {
        return ProblemResponses.problem(messages, status, code);
    }

    private static Role role(String name) {
        if (name != null) {
            for (Role role : Role.values()) {
                if (role.name().equals(name)) return role;
            }
        }
        throw new JsonRequests.Invalid();
    }
}
