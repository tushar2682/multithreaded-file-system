package com.filetransfer.core.dto;

import com.filetransfer.core.domain.TransferStatus;
import lombok.*;

import java.time.Instant;

/**
 * DTO to communicate job state back to the client / sender.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TransferJobResponse {
    private String jobId;
    private String originalFilename;
    private Long fileSizeBytes;
    private Integer totalChunks;
    private Integer chunksReceived;
    private double progressPercent;
    private TransferStatus status;
    private String aiClassifiedTag;
    private Boolean anomalyDetected;
    private String errorMessage;
    private Instant createdAt;
    private Instant updatedAt;
    private Instant completedAt;
}
