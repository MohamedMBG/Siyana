package ma.siyana.identity;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.UUID;
import ma.siyana.JsonRequests;
import ma.siyana.ProblemResponses;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/v1/auth")
public class SessionController {
    private static final String CLIENT = "X-Siyana-Client";
    private static final String COOKIE = "__Secure-siyana-refresh";
    private final SessionService sessions;
    private final MessageSource messages;

    public SessionController(SessionService sessions, MessageSource messages) {
        this.sessions = sessions;
        this.messages = messages;
    }

    record Login(JsonNode email, JsonNode password) {}

    record Refresh(String refreshToken) {}

    record Access(String accessToken, UUID accountId, boolean passwordChangeRequired) {}

    @PostMapping("/login")
    public ResponseEntity<Object> login(
            @RequestHeader(CLIENT) String client,
            @CookieValue(name = COOKIE, required = false) String cookie,
            @RequestBody Login login,
            HttpServletRequest request) {
        boolean web = isWeb(client);
        return response(
                web,
                sessions.login(
                        text(login.email()),
                        text(login.password()),
                        client,
                        request.getRemoteAddr(),
                        web ? cookie : null));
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
        } else if (!web) {
            throw new SessionService.InvalidRequest();
        }
        var response = ResponseEntity.noContent();
        if (web) {
            response.header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString());
        }
        return response.build();
    }

    /** Forced or voluntary change; the body is parsed after the session check. */
    @PostMapping("/password")
    public ResponseEntity<Void> changePassword(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String auth,
            @RequestBody(required = false) String json,
            HttpServletRequest request) {
        var caller = sessions.caller(auth);
        JsonNode body = JsonRequests.object(json);
        String current = body.path("currentPassword").stringValue(null);
        String next = body.path("newPassword").stringValue(null);
        if (body.size() != 2 || current == null || next == null) {
            throw new JsonRequests.Invalid();
        }
        sessions.changePassword(caller, current, next, request.getRemoteAddr());
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(SessionService.Rejected.class)
    public ProblemDetail rejected() {
        return problem(HttpStatus.UNAUTHORIZED, "SESSION_REJECTED");
    }

    @ExceptionHandler({
        MissingRequestHeaderException.class,
        HttpMessageNotReadableException.class,
        SessionService.InvalidRequest.class
    })
    public ProblemDetail badRequest() {
        return problem(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    @ExceptionHandler(LoginAttemptLimits.Throttled.class)
    public ResponseEntity<ProblemDetail> throttled() {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(
                        HttpHeaders.RETRY_AFTER,
                        Integer.toString(LoginAttemptLimits.WINDOW_SECONDS))
                .body(problem(HttpStatus.TOO_MANY_REQUESTS, "LOGIN_THROTTLED"));
    }

    @ExceptionHandler(SessionService.CurrentPasswordInvalid.class)
    public ProblemDetail currentPasswordInvalid() {
        return problem(HttpStatus.BAD_REQUEST, "CURRENT_PASSWORD_INVALID");
    }

    @ExceptionHandler(SessionService.PasswordPolicy.class)
    public ProblemDetail passwordPolicy() {
        return problem(HttpStatus.BAD_REQUEST, "PASSWORD_POLICY");
    }

    private ProblemDetail problem(HttpStatus status, String code) {
        return ProblemResponses.problem(messages, status, code);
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

    private static String text(JsonNode value) {
        return value == null ? null : value.stringValue(null);
    }

    private static ResponseEntity<Object> response(boolean web, SessionService.Tokens tokens) {
        var response = ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store");
        if (web) {
            return response.header(
                            HttpHeaders.SET_COOKIE, cookie(tokens.refreshToken(), null).toString())
                    .body(
                            new Access(
                                    tokens.accessToken(),
                                    tokens.accountId(),
                                    tokens.passwordChangeRequired()));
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
