package com.shayanalejandra.nouri.exception;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import lombok.extern.slf4j.Slf4j;

/**
 * Turns exceptions thrown anywhere under a controller into HTTP error responses, in one place.
 * Bodies use the standard "problem details" JSON format (RFC 9457):
 *   { "status": 409, "title": "Conflict", "detail": "An account already exists for this user", "instance": "/api/me" }
 *
 * Extending ResponseEntityExceptionHandler also gives Spring's own errors the same format,
 * e.g. 400 for a failed @Valid check or unreadable JSON (like "role": "ADMIN").
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(NotFoundException.class)
    public ProblemDetail handleNotFound(NotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(ForbiddenException.class)
    public ProblemDetail handleForbidden(ForbiddenException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, e.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    public ProblemDetail handleConflict(ConflictException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(BadRequestException.class)
    public ProblemDetail handleBadRequest(BadRequestException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    /** Stripe trouble: log the details for us, send the client a generic message (same as handleFirestore). */
    @ExceptionHandler(PaymentProviderException.class)
    public ProblemDetail handlePaymentProvider(PaymentProviderException e) {
        log.error("Stripe error: {}", e.getMessage(), e);
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
                "The payment service is not available right now. Please try again.");
    }

    /** Database trouble: log the details for us, send the client a generic message. */
    @ExceptionHandler(FirestoreAccessException.class)
    public ProblemDetail handleFirestore(FirestoreAccessException e) {
        log.error("Firestore error", e);
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "Something went wrong on our side. Please try again.");
    }

    /**
     * 400 when a @Valid request body fails its checks (@NotBlank, @Positive, @Future...).
     * Spring's default only says "Invalid request content."; this adds which fields failed and why:
     *   { "status": 400, "detail": "Some fields are missing or invalid",
     *     "errors": { "categoryId": "must not be blank", "regularPrice": "price is required" } }
     * getFieldErrors(): one entry per failed check. putIfAbsent keeps the first message when a field fails twice.
     */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e,
                                                                  HttpHeaders headers,
                                                                  HttpStatusCode status,
                                                                  WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors()
                .forEach(error -> errors.putIfAbsent(error.getField(), error.getDefaultMessage()));

        ProblemDetail problem = e.getBody(); //Spring's 400 problem detail (status, title, instance)
        problem.setDetail("Some fields are missing or invalid");
        problem.setProperty("errors", errors);

        return handleExceptionInternal(e, problem, headers, status, request);
    }
}
