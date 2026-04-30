package com.filetransfer.core.domain;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * Represents a single file transfer job initiated by a sender server.
 */
@Entity
@Table(name = "transfer_jobs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = {"sender", "receiver"})
public class TransferJob {

    @Id
    @Column(name = "job_id", nullable = false, updatable = false)
    private String jobId;

    @Column(name = "original_filename", nullable = false)
    private String originalFilename;

    @Column(name = "file_size_bytes", nullable = false)
    private Long fileSizeBytes;

    @Column(name = "total_chunks", nullable = false)
    private Integer totalChunks;

    @Column(name = "chunks_received")
    @Builder.Default
    private Integer chunksReceived = 0;

    @Column(name = "chunk_size_bytes", nullable = false)
    private Integer chunkSizeBytes;

    @Column(name = "file_checksum", nullable = false)
    private String fileChecksum;  // SHA-256 of full file

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    private TransferStatus status = TransferStatus.PENDING;

    @Column(name = "sender_service_id", nullable = false)
    private String senderServiceId;   // Authenticated server identity (from JWT sub)

    @Column(name = "receiver_service_id", nullable = false)
    private String receiverServiceId;

    @Column(name = "source_ip")
    private String sourceIp;

    @Column(name = "destination_url", nullable = false)
    private String destinationUrl;

    @Column(name = "content_type")
    private String contentType;

    @Column(name = "error_message", length = 2000)
    private String errorMessage;

    @Column(name = "retry_count")
    @Builder.Default
    private Integer retryCount = 0;

    @Column(name = "ai_classified_tag")
    private String aiClassifiedTag;

    @Column(name = "anomaly_detected")
    @Builder.Default
    private Boolean anomalyDetected = false;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @PrePersist
    public void generateId() {
        if (this.jobId == null || this.jobId.isBlank()) {
            this.jobId = UUID.randomUUID().toString();
        }
    }

    public double getProgressPercent() {
        if (totalChunks == null || totalChunks == 0) return 0.0;
        return (chunksReceived * 100.0) / totalChunks;
    }

    public boolean isComplete() {
        return TransferStatus.COMPLETED.equals(this.status);
    }

    public boolean isFailed() {
        return TransferStatus.FAILED.equals(this.status);
    }

    public boolean isCancelled() {
        return TransferStatus.CANCELLED.equals(this.status);
    }
}
