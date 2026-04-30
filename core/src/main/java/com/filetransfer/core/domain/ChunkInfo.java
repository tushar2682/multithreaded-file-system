package com.filetransfer.core.domain;

import jakarta.persistence.*;
import lombok.*;

/**
 * Tracks receipt of each individual chunk for a TransferJob.
 */
@Entity
@Table(name = "transfer_chunks",
        uniqueConstraints = @UniqueConstraint(columnNames = {"job_id", "chunk_index"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChunkInfo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "job_id", nullable = false)
    private String jobId;

    @Column(name = "chunk_index", nullable = false)
    private Integer chunkIndex;

    @Column(name = "chunk_size", nullable = false)
    private Integer chunkSize;

    @Column(name = "chunk_checksum", nullable = false)
    private String chunkChecksum;  // SHA-256 of this chunk

    @Column(name = "received", nullable = false)
    @Builder.Default
    private Boolean received = false;

    @Column(name = "verified", nullable = false)
    @Builder.Default
    private Boolean verified = false;

    @Column(name = "retry_count")
    @Builder.Default
    private Integer retryCount = 0;
}
