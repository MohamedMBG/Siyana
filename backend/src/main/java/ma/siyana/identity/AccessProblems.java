package ma.siyana.identity;

import ma.siyana.ProblemResponses;
import org.springframework.context.MessageSource;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Session and role refusals of protected endpoints. Ordered before the catch-all of {@link
 * ProblemResponses}; a controller's own handler still takes precedence.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class AccessProblems {
    private final MessageSource messages;

    public AccessProblems(MessageSource messages) {
        this.messages = messages;
    }

    @ExceptionHandler(SessionService.Rejected.class)
    public ResponseEntity<ProblemDetail> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.WWW_AUTHENTICATE, "Bearer realm=\"siyana\"")
                .body(
                        ProblemResponses.problem(
                                messages, HttpStatus.UNAUTHORIZED, "SESSION_REJECTED"));
    }

    @ExceptionHandler(Accounts.Forbidden.class)
    public ProblemDetail forbidden() {
        return ProblemResponses.problem(messages, HttpStatus.FORBIDDEN, "ACCESS_DENIED");
    }

    @ExceptionHandler(SessionService.PasswordChangeRequired.class)
    public ProblemDetail passwordChangeRequired() {
        return ProblemResponses.problem(messages, HttpStatus.FORBIDDEN, "PASSWORD_CHANGE_REQUIRED");
    }
}
