package com.filetransfer.core.domain;

/**
 * Enum representing all possible states of a file transfer job.
 */
public enum TransferStatus {
    /** Job has been accepted but no chunks sent yet */
    PENDING,
    /** Chunks are actively being transferred */
    IN_PROGRESS,
    /** All chunks received and file is being assembled */
    ASSEMBLING,
    /** File assembled and checksum verified successfully */
    COMPLETED,
    /** Transfer failed due to error or checksum mismatch */
    FAILED,
    /** Transfer was cancelled by sender or admin */
    CANCELLED,
    /** Paused for AI-advised scheduling reasons */
    PAUSED,
    /** Duplicate job — rejected by deduplication layer */
    DUPLICATE_REJECTED
}
