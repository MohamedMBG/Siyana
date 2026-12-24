package ma.siyana.assets;

import java.util.List;
import java.util.UUID;
import ma.siyana.identity.Accounts;
import ma.siyana.identity.SessionService;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** Business reads of the site and line structure, limited to the caller's assigned sites. */
@RestController
public class StructureController {
    private final SessionService sessions;
    private final Accounts accounts;
    private final Sites sites;

    StructureController(SessionService sessions, Accounts accounts, Sites sites) {
        this.sessions = sessions;
        this.accounts = accounts;
        this.sites = sites;
    }

    // Every role reads the structure (CDC, section 3), an account without a role reads nothing,
    // and ADMIN does not widen the sites (ADR-031).
    @GetMapping("/api/v1/sites")
    public List<Sites.Site> list(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth) {
        UUID account = sessions.authorize(auth);
        if (accounts.roles(account).isEmpty()) {
            throw new Accounts.Forbidden();
        }
        return sites.list(accounts.sites(account));
    }
}
