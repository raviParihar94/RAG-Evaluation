package com.beelive.rag_eval.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleException(Exception ex, HttpServletRequest request) {
        HttpStatusCode status = resolveStatus(ex);
        String message = resolveMessage(ex);
        if (status.is5xxServerError()) {
            // The exception text can contain SQL or other internals, so the client gets only a reference to the log.
            String reference = UUID.randomUUID().toString();
            log.error("Error {} handling {} {}", reference, request.getMethod(), request.getRequestURI(), ex);
            message = "Something went wrong. Reference: " + reference;
        } else {
            log.warn("Rejected {} {} with {}", request.getMethod(), request.getRequestURI(), status.value(), ex);
        }

        ErrorResponse body = new ErrorResponse(
                Instant.now(), status.value(), message, request.getRequestURI()
        );
        return ResponseEntity.status(status).body(body);
    }

    private String resolveMessage(Exception ex) {
        if (ex instanceof BindException invalid) {
            return invalid.getFieldErrors().stream()
                    .map(error -> error.getField() + " " + error.getDefaultMessage())
                    .sorted()
                    .collect(Collectors.joining("; "));
        }
        if (ex instanceof HandlerMethodValidationException invalid) {
            return invalid.getParameterValidationResults().stream()
                    .flatMap(result -> result.getResolvableErrors().stream()
                            .map(error -> result.getMethodParameter().getParameterName() + " " + error.getDefaultMessage()))
                    .sorted()
                    .collect(Collectors.joining("; "));
        }
        // After validation errors, which are a subtype with more useful details.
        if (ex instanceof ResponseStatusException rejected && rejected.getReason() != null) {
            return rejected.getReason();
        }
        return ex.getMessage();
    }

    private HttpStatusCode resolveStatus(Exception ex) {
        // Spring MVC exceptions (missing parameters, unsupported methods, oversized uploads) carry their own status.
        if (ex instanceof org.springframework.web.ErrorResponse springError) {
            return springError.getStatusCode();
        }
        if (ex instanceof AuthenticationException) {
            return HttpStatus.UNAUTHORIZED;
        }
        if (ex instanceof NoSuchElementException) {
            return HttpStatus.NOT_FOUND;
        }
        if (ex instanceof IllegalArgumentException
                || ex instanceof HttpMessageNotReadableException
                || ex instanceof TypeMismatchException) {
            return HttpStatus.BAD_REQUEST;
        }
        return HttpStatus.INTERNAL_SERVER_ERROR;
    }
}

record ErrorResponse(Instant timestamp, int status, String message, String path) {}
