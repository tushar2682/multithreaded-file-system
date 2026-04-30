package com.filetransfer.security.handler;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.filetransfer.core.dto.ApiResponse;
import com.filetransfer.core.exception.ChecksumException;
import com.filetransfer.core.exception.DuplicateTransferException;
import com.filetransfer.core.exception.TransferJobNotFoundException;
import com.filetransfer.core.exception.UnauthorizedServerException;
import com.filetransfer.security.jwt.JwtValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.util.stream.Collectors;

/**
 * Global exception handler for all REST controllers.
 *
 * Every unwanted/unauthorized scenario is caught here and returns
 * a uniform, structured JSON response so the caller knows exactly why
 * they were rejected — without leaking internal details.
 */
@RestControllerAdvice
@RequiredArgsConstructor
@Slf4j
public class GlobalExceptionHandler {

    private final ObjectMapper objectMapper;

    @ExceptionHandler(JwtValidationException.class)
    public ResponseEntity<ApiResponse<?>> handleJwtValidation(JwtValidationException ex, WebRequest request) {
        log.warn("[SECURITY] JWT validation failed: {} path={}", ex.getMessage(), request.getDescription(false));
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiResponse.error(ex.getMessage(), "JWT_" + ex.getErrorCode()));
    }

    @ExceptionHandler(UnauthorizedServerException.class)
    public ResponseEntity<ApiResponse<?>> handleUnauthorizedServer(UnauthorizedServerException ex, WebRequest request) {
        log.error("[SECURITY] Unauthorized server access attempt: {} path={}", ex.getMessage(), request.getDescription(false));
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiResponse.error(ex.getMessage(), "UNAUTHORIZED_SERVER"));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiResponse<?>> handleAuthentication(AuthenticationException ex, WebRequest request) {
        log.warn("[SECURITY] Authentication failed: {} path={}", ex.getMessage(), request.getDescription(false));
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiResponse.error("Authentication required: " + ex.getMessage(), "AUTH_REQUIRED"));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<?>> handleAccessDenied(AccessDeniedException ex, WebRequest request) {
        log.warn("[SECURITY] Access denied: {} path={}", ex.getMessage(), request.getDescription(false));
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiResponse.error("Access denied: insufficient role for this operation.", "ACCESS_DENIED"));
    }

    @ExceptionHandler(ChecksumException.class)
    public ResponseEntity<ApiResponse<?>> handleChecksum(ChecksumException ex) {
        log.error("[INTEGRITY] Checksum mismatch: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(ApiResponse.error(ex.getMessage(), "CHECKSUM_MISMATCH"));
    }

    @ExceptionHandler(DuplicateTransferException.class)
    public ResponseEntity<ApiResponse<?>> handleDuplicate(DuplicateTransferException ex) {
        log.warn("[DEDUP] Duplicate transfer rejected: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiResponse.error(ex.getMessage(), "DUPLICATE_TRANSFER"));
    }

    @ExceptionHandler(TransferJobNotFoundException.class)
    public ResponseEntity<ApiResponse<?>> handleNotFound(TransferJobNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ApiResponse.error(ex.getMessage(), "JOB_NOT_FOUND"));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<?>> handleFileTooLarge(MaxUploadSizeExceededException ex) {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                .body(ApiResponse.error("File too large. Max allowed size exceeded.", "FILE_TOO_LARGE"));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<?>> handleValidation(MethodArgumentNotValidException ex) {
        String errors = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiResponse.error("Validation failed: " + errors, "VALIDATION_ERROR"));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<?>> handleIllegalArg(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiResponse.error(ex.getMessage(), "BAD_REQUEST"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<?>> handleGeneric(Exception ex, WebRequest request) {
        log.error("[ERROR] Unhandled exception at {}: {}", request.getDescription(false), ex.getMessage(), ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.error("An internal error occurred. Please contact support.", "INTERNAL_ERROR"));
    }
}
