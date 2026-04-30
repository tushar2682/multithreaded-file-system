package com.filetransfer.core.util;

import com.filetransfer.core.dto.ChunkData;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;

/**
 * Utility for splitting files/byte arrays into ordered chunks.
 * Thread-safe and stateless.
 */
@UtilityClass
@Slf4j
public class ChunkingUtil {

    /** Default chunk size: 4 MB */
    public static final int DEFAULT_CHUNK_SIZE_BYTES = 4 * 1024 * 1024;

    /** Minimum allowed chunk size: 64 KB */
    public static final int MIN_CHUNK_SIZE_BYTES = 64 * 1024;

    /** Maximum allowed chunk size: 64 MB */
    public static final int MAX_CHUNK_SIZE_BYTES = 64 * 1024 * 1024;

    /**
     * Split a byte array into ordered ChunkData objects with per-chunk SHA-256 checksums.
     *
     * @param fileBytes     Full file content
     * @param jobId         The parent TransferJob ID
     * @param chunkSizeBytes Size of each chunk
     * @return Ordered list of ChunkData
     */
    public static List<ChunkData> split(byte[] fileBytes, String jobId, int chunkSizeBytes) {
        validateChunkSize(chunkSizeBytes);
        int totalChunks = calculateTotalChunks(fileBytes.length, chunkSizeBytes);
        List<ChunkData> chunks = new ArrayList<>(totalChunks);

        log.debug("Splitting {} bytes into {} chunks of {} bytes each for job {}",
                fileBytes.length, totalChunks, chunkSizeBytes, jobId);

        for (int i = 0; i < totalChunks; i++) {
            int start = i * chunkSizeBytes;
            int end = Math.min(start + chunkSizeBytes, fileBytes.length);
            byte[] chunkBytes = new byte[end - start];
            System.arraycopy(fileBytes, start, chunkBytes, 0, chunkBytes.length);

            String checksum = ChecksumUtil.computeChecksum(chunkBytes);
            chunks.add(ChunkData.builder()
                    .jobId(jobId)
                    .chunkIndex(i)
                    .totalChunks(totalChunks)
                    .data(chunkBytes)
                    .chunkChecksum(checksum)
                    .isLast(i == totalChunks - 1)
                    .build());
        }
        return chunks;
    }

    /**
     * Calculate number of chunks for a given file size and chunk size.
     */
    public static int calculateTotalChunks(long fileSizeBytes, int chunkSizeBytes) {
        if (fileSizeBytes == 0) return 0;
        return (int) Math.ceil((double) fileSizeBytes / chunkSizeBytes);
    }

    /**
     * Determine an S-curve optimal chunk size based on file size.
     * Small files → small chunks. Large files → larger chunks.
     */
    public static int adaptiveChunkSize(long fileSizeBytes) {
        if (fileSizeBytes < 1024 * 1024) {         // < 1 MB → 64 KB chunks
            return MIN_CHUNK_SIZE_BYTES;
        } else if (fileSizeBytes < 100 * 1024 * 1024) { // 1–100 MB → 4 MB chunks
            return DEFAULT_CHUNK_SIZE_BYTES;
        } else {                                         // > 100 MB → 16 MB chunks
            return 16 * 1024 * 1024;
        }
    }

    private static void validateChunkSize(int chunkSizeBytes) {
        if (chunkSizeBytes < MIN_CHUNK_SIZE_BYTES || chunkSizeBytes > MAX_CHUNK_SIZE_BYTES) {
            throw new IllegalArgumentException(
                    "Chunk size must be between " + MIN_CHUNK_SIZE_BYTES + " and " +
                    MAX_CHUNK_SIZE_BYTES + " bytes, got: " + chunkSizeBytes);
        }
    }
}
