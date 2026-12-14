package ma.siyana.identity;

import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class SessionController {
    private static final String CLIENT = "X-Siyana-Client";
    private static final String COOKIE = "__Secure-siyana-refresh";
    private final SessionService sessions;

    public SessionController(SessionService sessions) {
        this.sessions = sessions;
    }

    record Login(String email, String password) {}

    record Refresh(String refreshToken) {}

    record Access(String accessToken) {}

    @PostMapping("/login")
    public ResponseEntity<Object> login(
            @RequestHeader(CLIENT) String client, @RequestBody Login login) {
        return response(isWeb(client), sessions.login(login.email(), login.password(), client));
    }

    @PostMapping("/refresh")
    public ResponseEntity<Object> refresh(
            @RequestHeader(CLIENT) String client,
            @CookieValue(name = COOKIE, required = false) String cookie,
            @RequestBody(required = false) Refresh request) {
        boolean web = isWeb(client);
        return response(web, sessions.refresh(credential(web, cookie, request), client));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @RequestHeader(CLIENT) String client,
            @CookieValue(name = COOKIE, required = false) String cookie,
            @RequestBody(required = false) Refresh request) {
        boolean web = isWeb(client);
        String token = credential(web, cookie, request);
        if (token != null) {
            sessions.logout(token, client);
        }
        var response = ResponseEntity.noContent();
        if (web) {
            response.header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString());
        }
        return response.build();
    }

    @ExceptionHandler(SessionService.Rejected.class)
    public ProblemDetail rejected() {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.UNAUTHORIZED, "Invalid credentials or session.");
    }

    private static boolean isWeb(String client) {
        if ("web".equals(client)) {
            return true;
        }
        if ("mobile".equals(client)) {
            return false;
        }
        throw new SessionService.Rejected();
    }

    private static String credential(boolean web, String cookie, Refresh request) {
        return web ? cookie : request == null ? null : request.refreshToken();
    }

    private static ResponseEntity<Object> response(boolean web, SessionService.Tokens tokens) {
        var response = ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store");
        if (web) {
            return response.header(
                            HttpHeaders.SET_COOKIE, cookie(tokens.refreshToken(), null).toString())
                    .body(new Access(tokens.accessToken()));
        }
        return response.body(tokens);
    }

    private static ResponseCookie cookie(String token, Duration maxAge) {
        var builder =
                ResponseCookie.from(COOKIE, token)
                        .httpOnly(true)
                        .secure(true)
                        .sameSite("Strict")
                        .path("/api/v1/auth");
        if (maxAge != null) {
            builder.maxAge(maxAge);
        }
        return builder.build();
    }
}
