package com.filetransfer.core.exception;

/** Thrown when a duplicate transfer job is detected. */
public class DuplicateTransferException extends RuntimeException {
    public DuplicateTransferException(String jobId) {
        super("Duplicate transfer job rejected: " + jobId);
    }
}
