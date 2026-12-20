package com.camunda.tam.animalpic.exception;

import com.camunda.tam.animalpic.model.ApiError;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.UUID;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private String reqId() {
        String id = MDC.get("requestId");
        return (id == null || id.isBlank()) ? UUID.randomUUID().toString() : id;
    }

    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<ApiError> handleRateLimit(RateLimitExceededException ex) {
        String id = reqId();
        log.warn("event=rate_limit outcome=REJECTED requestId={}", id);
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(new ApiError(
            "Too many requests",
            "You have reached the fetch limit for this minute. Please wait a moment and try again.",
            429,
            id
        ));
    }

    @ExceptionHandler(ExternalApiException.class)
    public ResponseEntity<ApiError> handleExternal(ExternalApiException ex) {
        String id = reqId();
        log.warn("event=external_api_error outcome=FAILED requestId={} detail={}", id, ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(new ApiError(
            "Upstream service unavailable",
            "We could not fetch a new animal image right now. Please try again shortly.",
            502,
            id
        ));
    }

    @ExceptionHandler(ImageNotFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(ImageNotFoundException ex) {
        String id = reqId();
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiError(
            "No image available",
            "No animal image has been saved yet. Call POST /images/fetch first.",
            404,
            id
        ));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> handleUnknownRoute(NoResourceFoundException ex) {
        String id = reqId();
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiError(
            "Endpoint not found",
            "That URL does not exist. Try POST /images/fetch, GET /images/latest, or /swagger-ui.html.",
            404,
            id
        ));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception ex) {
        String id = reqId();
        log.error("event=unexpected_error outcome=FAILED requestId={}", id, ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiError(
            "Something went wrong",
            "The server hit an unexpected problem. Share this reference ID with support if it continues.",
            500,
            id
        ));
    }
}
