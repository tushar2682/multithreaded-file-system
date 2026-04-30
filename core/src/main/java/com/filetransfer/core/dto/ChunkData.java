package com.filetransfer.core.dto;

import lombok.*;

/**
 * DTO carrying raw chunk bytes plus metadata during transfer.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChunkData {
    private String jobId;
    private Integer chunkIndex;
    private Integer totalChunks;
    private byte[] data;
    private String chunkChecksum;
    private boolean isLast;
}
