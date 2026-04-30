package com.filetransfer.core.exception;

/** Thrown when a transfer job cannot be found. */
public class TransferJobNotFoundException extends RuntimeException {
    public TransferJobNotFoundException(String jobId) {
        super("Transfer job not found: " + jobId);
    }
}
