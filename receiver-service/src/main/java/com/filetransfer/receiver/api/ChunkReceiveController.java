package com.filetransfer.receiver.api;

import com.filetransfer.core.dto.ApiResponse;
import com.filetransfer.receiver.service.AssemblyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.file.Path;
import java.util.Map;

/**
 * Receiver REST API — accepts chunk uploads and finalize signals.
 *
 * All endpoints require ROLE_SENDER or ROLE_ADMIN.
 * Unknown servers are blocked by security filters before reaching here.
 */
@RestController
@RequestMapping("/api/v1/receive")
@RequiredArgsConstructor
@Slf4j
public class ChunkReceiveController {

    private final AssemblyService assemblyService;

    /**
     * Receive a single file chunk.
     * Headers carry all metadata; body is raw bytes.
     */
    @PostMapping(value = "/chunk", consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    @PreAuthorize("hasAnyRole('SENDER', 'ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, String>>> receiveChunk(
            @RequestHeader("X-Job-Id") String jobId,
            @RequestHeader("X-Chunk-Index") int chunkIndex,
            @RequestHeader("X-Total-Chunks") int totalChunks,
            @RequestHeader("X-Chunk-Checksum") String checksum,
            @RequestBody byte[] data) {

        log.debug("[RECEIVER] Chunk received: job={} chunk={}/{} size={}",
                jobId, chunkIndex + 1, totalChunks, data.length);

        assemblyService.receiveChunk(jobId, chunkIndex, totalChunks, checksum, data);

        return ResponseEntity.ok(ApiResponse.success("Chunk accepted",
                Map.of("jobId", jobId, "chunkIndex", String.valueOf(chunkIndex))));
    }

    /**
     * Finalize assembly of a completed job.
     */
    @PostMapping("/finalize/{jobId}")
    @PreAuthorize("hasAnyRole('SENDER', 'ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, String>>> finalizeTransfer(
            @PathVariable String jobId,
            @RequestHeader("X-Total-Chunks") int totalChunks,
            @RequestHeader("X-Expected-Checksum") String expectedChecksum) {

        log.info("[RECEIVER] Finalize request: job={} chunks={}", jobId, totalChunks);
        Path assembled = assemblyService.finalizeAssembly(jobId, totalChunks, expectedChecksum);

        return ResponseEntity.ok(ApiResponse.success("File assembled and verified",
                Map.of("jobId", jobId, "storedPath", assembled.toString())));
    }
}
