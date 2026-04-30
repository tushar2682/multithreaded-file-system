package com.filetransfer.core.exception;

/** Thrown when an unauthorized or unknown server attempts access. */
public class UnauthorizedServerException extends RuntimeException {
    public UnauthorizedServerException(String message) { super(message); }
    public UnauthorizedServerException(String message, Throwable cause) { super(message, cause); }
}
