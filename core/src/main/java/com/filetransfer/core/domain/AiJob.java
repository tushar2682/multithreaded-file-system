package com.filetransfer.core.domain;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ai_jobs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiJob {

    @Id
    @Column(name = "ai_job_id", nullable = false, updatable = false)
    private String aiJobId;

    @Column(name = "transfer_job_id", nullable = false)
    private String transferJobId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    private AiJobStatus status = AiJobStatus.QUEUED;

    @Column(name = "model", length = 200)
    private String model;

    @Column(name = "result_tag", length = 200)
    private String resultTag;

    @Column(name = "error_message", length = 2000)
    private String errorMessage;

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
        if (this.aiJobId == null || this.aiJobId.isBlank()) {
            this.aiJobId = UUID.randomUUID().toString();
        }
    }
}

