package com.shayanalejandra.nouri.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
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

    /** Database trouble: log the details for us, send the client a generic message. */
    @ExceptionHandler(FirestoreAccessException.class)
    public ProblemDetail handleFirestore(FirestoreAccessException e) {
        log.error("Firestore error", e);
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "Something went wrong on our side. Please try again.");
    }
}
