package dev.commercepath.spring.rest;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns every error into an RFC 9457 problem detail, sent as application/problem+json. The base class already
 * does this for Spring MVC's own exceptions; this class adds the application's exceptions and a list of
 * field errors for invalid requests.
 */
@RestControllerAdvice
public class ApiErrors extends ResponseEntityExceptionHandler {

    // region domain
    @ExceptionHandler
    ProblemDetail keyReused(IdempotentOrders.KeyReusedException e) {
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, "idempotency-key-reused",
                "Idempotency-Key is already used", e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail inProgress(IdempotentOrders.RequestInProgressException e) {
        return problem(HttpStatus.CONFLICT, "request-in-progress",
                "A request is outstanding for this Idempotency-Key", e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail invalidKey(IdempotencyKey.InvalidException e) {
        return problem(HttpStatus.BAD_REQUEST, "idempotency-key-invalid", "Idempotency-Key is invalid", e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail unknownSku(IdempotentOrders.UnknownSkuException e) {
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, "unknown-sku", "Unknown product", e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail orderNotFound(IdempotentOrders.OrderNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "order-not-found", "Order not found", e.getMessage());
    }
    // endregion domain

    // region unexpected
    /** Anything else is a bug. Log it with the stack trace, and tell the client nothing about the code. */
    @ExceptionHandler
    ProblemDetail unexpected(Exception e) {
        logger.error("Unexpected error", e);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "internal-error", "Something went wrong",
                "The error has been logged.");
    }
    // endregion unexpected

    // region missing-key
    @Override
    protected ResponseEntity<Object> handleServletRequestBindingException(
            ServletRequestBindingException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (ex instanceof MissingRequestHeaderException missing
                && missing.getHeaderName().equalsIgnoreCase("Idempotency-Key")) {
            ProblemDetail body = problem(HttpStatus.BAD_REQUEST, "idempotency-key-missing",
                    "Idempotency-Key is missing", "Send a new UUID in the Idempotency-Key header with each new order.");
            return handleExceptionInternal(ex, body, headers, status, request);
        }
        return super.handleServletRequestBindingException(ex, headers, status, request);
    }
    // endregion missing-key

    // region validation
    /** A @Valid request body failed its constraints. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<Map<String, String>> errors = new ArrayList<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            errors.add(Map.of("field", error.getField(), "message", message(error)));
        }
        return handleExceptionInternal(ex, invalid(errors), headers, status, request);
    }

    /** A constraint on a method parameter, such as a header, failed: Spring raises a different exception. */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<Map<String, String>> errors = new ArrayList<>();
        ex.getParameterValidationResults().forEach(result -> {
            for (MessageSourceResolvable error : result.getResolvableErrors()) {
                String field = error instanceof FieldError fieldError
                        ? fieldError.getField()
                        : result.getMethodParameter().getParameterName();
                errors.add(Map.of("field", String.valueOf(field), "message", message(error)));
            }
        });
        return handleExceptionInternal(ex, invalid(errors), headers, status, request);
    }

    private static ProblemDetail invalid(List<Map<String, String>> errors) {
        errors.sort((a, b) -> a.get("field").compareTo(b.get("field")));   // a stable order for clients and tests
        ProblemDetail body = problem(HttpStatus.BAD_REQUEST, "invalid-request", "Invalid request",
                "Correct the fields listed in errors and send the request again.");
        body.setProperty("errors", errors);
        return body;
    }
    // endregion validation

    private static String message(MessageSourceResolvable error) {
        return Objects.requireNonNullElse(error.getDefaultMessage(), "is invalid");
    }

    // region problem
    private static ProblemDetail problem(HttpStatus status, String type, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("https://example.com/problems/" + type));   // a real API links its own docs
        problem.setTitle(title);
        return problem;
    }
    // endregion problem
}
