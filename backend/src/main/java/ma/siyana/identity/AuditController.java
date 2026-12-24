package ma.siyana.identity;

import java.util.regex.Pattern;
import ma.siyana.JsonRequests;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Administration events are reserved to ADMIN (ADR-031, ADR-035). */
@RestController
public class AuditController {
    private static final int DEFAULT_LIMIT = 50;
    private static final int MAX_LIMIT = 100;
    private static final Pattern POSITIVE = Pattern.compile("[1-9][0-9]{0,18}");

    private final SessionService sessions;
    private final Accounts accounts;
    private final AuditTrail trail;

    AuditController(SessionService sessions, Accounts accounts, AuditTrail trail) {
        this.sessions = sessions;
        this.accounts = accounts;
        this.trail = trail;
    }

    // Parameters are parsed after the role check, so an unauthorised caller learns nothing.
    @GetMapping("/api/v1/admin/audit-events")
    public AuditTrail.Page list(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @RequestParam(required = false) String limit,
            @RequestParam(required = false) String before) {
        accounts.require(sessions.authorize(auth), Role.ADMIN);
        long size = limit == null ? DEFAULT_LIMIT : positive(limit);
        if (size > MAX_LIMIT) {
            throw new JsonRequests.Invalid();
        }
        return trail.page((int) size, before == null ? null : positive(before));
    }

    private static long positive(String text) {
        if (POSITIVE.matcher(text).matches()) {
            try {
                return Long.parseLong(text);
            } catch (NumberFormatException overflow) {
                throw new JsonRequests.Invalid();
            }
        }
        throw new JsonRequests.Invalid();
    }
}
