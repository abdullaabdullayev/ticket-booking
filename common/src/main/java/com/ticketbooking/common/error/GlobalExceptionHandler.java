package com.ticketbooking.common.error;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.net.URI;
import java.util.List;
import java.util.Map;

/**
 * Translates exceptions into RFC 7807 {@code application/problem+json} responses.
 * <p>
 * Every error body has the same shape, so clients handle failures uniformly:
 * <pre>
 * {
 *   "type": "urn:ticket-booking:error:seat-already-held",
 *   "title": "Seat is not available",
 *   "status": 409,
 *   "detail": "2 of the requested seats are already held",
 *   "code": "SEAT_ALREADY_HELD"
 * }
 * </pre>
 * Lost optimistic locks and lock timeouts become {@code 409 CONCURRENT_MODIFICATION} rather than 500,
 * because under high concurrency they are an expected outcome, not a bug.
 * Internal exception messages are never exposed for unexpected errors.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    public ProblemDetail handleBusiness(BusinessException ex) {
        ProblemDetail problem = problem(ex.getErrorCode(), ex.getMessage());
        ex.getDetails().forEach(problem::setProperty);
        return problem;
    }

    @ExceptionHandler({OptimisticLockingFailureException.class, PessimisticLockingFailureException.class})
    public ProblemDetail handleLockFailure(RuntimeException ex) {
        log.debug("Concurrent modification: {}", ex.getMessage());
        return problem(CommonErrorCode.CONCURRENT_MODIFICATION,
                "The resource was changed by another request, please retry");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        List<Map<String, String>> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> Map.of("field", e.getField(), "message", String.valueOf(e.getDefaultMessage())))
                .toList();
        ProblemDetail problem = problem(CommonErrorCode.VALIDATION_FAILED, "One or more fields are invalid");
        problem.setProperty("errors", errors);
        return problem;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleUnreadable(HttpMessageNotReadableException ex) {
        return problem(CommonErrorCode.MALFORMED_REQUEST, "Request body is missing or malformed");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return problem(CommonErrorCode.MALFORMED_REQUEST, "Parameter '" + ex.getName() + "' has an invalid value");
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {
        // Spring MVC's own failures (unknown route, missing parameter, wrong method, ...) keep their 4xx status
        if (ex instanceof ErrorResponse errorResponse && errorResponse.getStatusCode().is4xxClientError()) {
            return frameworkProblem(errorResponse);
        }
        log.error("Unhandled exception", ex);
        return problem(CommonErrorCode.INTERNAL_ERROR, "An unexpected error occurred");
    }

    private static ProblemDetail frameworkProblem(ErrorResponse errorResponse) {
        HttpStatusCode status = errorResponse.getStatusCode();
        HttpStatus known = HttpStatus.resolve(status.value());
        String code = known != null ? known.name() : "HTTP_" + status.value();
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, errorResponse.getBody().getDetail());
        problem.setTitle(errorResponse.getBody().getTitle());
        problem.setType(URI.create("urn:ticket-booking:error:" + code.toLowerCase().replace('_', '-')));
        problem.setProperty("code", code);
        return problem;
    }

    /** Builds the standard problem body; also used by filters and security handlers that run outside MVC. */
    public static ProblemDetail problem(ErrorCode code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(code.status(), detail);
        problem.setTitle(code.title());
        problem.setType(URI.create("urn:ticket-booking:error:" + code.code().toLowerCase().replace('_', '-')));
        problem.setProperty("code", code.code());
        return problem;
    }
}
