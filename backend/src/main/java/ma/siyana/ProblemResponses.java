package ma.siyana;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ProblemResponses {
    private static final Logger LOG = LoggerFactory.getLogger(ProblemResponses.class);
    private final MessageSource messages;

    public ProblemResponses(MessageSource messages) {
        this.messages = messages;
    }

    @ExceptionHandler({JsonRequests.Invalid.class, HttpMessageNotReadableException.class})
    public ProblemDetail invalidRequest() {
        return problem(messages, HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> unhandled(Exception exception) {
        if (exception instanceof ErrorResponse error) {
            HttpStatusCode status = error.getStatusCode();
            String code = status.is4xxClientError() ? "INVALID_REQUEST" : "INTERNAL_ERROR";
            return ResponseEntity.status(status)
                    .headers(error.getHeaders())
                    .body(problem(messages, status, code));
        }
        // Only the type is logged: driver messages can contain request data.
        LOG.error("Unhandled request failure: {}", exception.getClass().getName());
        return ResponseEntity.internalServerError()
                .body(problem(messages, HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR"));
    }

    public static ProblemDetail problem(
            MessageSource messages, HttpStatusCode status, String code) {
        String detail = messages.getMessage(code, null, LocaleContextHolder.getLocale());
        var problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(detail);
        problem.setProperty("code", code);
        return problem;
    }
}
