package com.filetransfer.security.jwt;

/** Thrown when JWT validation fails — carries structured error code. */
public class JwtValidationException extends RuntimeException {
    private final JwtErrorCode errorCode;

    public JwtValidationException(String message, JwtErrorCode errorCode) {
        super(message);
        this.errorCode = errorCode;
    }

    public JwtErrorCode getErrorCode() {
        return errorCode;
    }
}
