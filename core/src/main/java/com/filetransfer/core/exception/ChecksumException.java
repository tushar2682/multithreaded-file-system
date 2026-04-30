package com.filetransfer.core.exception;

/** Thrown when a SHA-256 checksum does not match expected value. */
public class ChecksumException extends RuntimeException {
    public ChecksumException(String message) { super(message); }
    public ChecksumException(String message, Throwable cause) { super(message, cause); }
}
