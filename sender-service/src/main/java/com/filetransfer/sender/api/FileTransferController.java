package com.filetransfer.sender.api;

import com.filetransfer.core.domain.TransferJob;
import com.filetransfer.core.dto.ApiResponse;
import com.filetransfer.core.dto.TransferJobResponse;
import com.filetransfer.core.exception.TransferJobNotFoundException;
import com.filetransfer.sender.repository.TransferJobRepository;
import com.filetransfer.sender.service.TransferOrchestrator;
import io.micrometer.core.annotation.Timed;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;

/**
 * REST API for sending server to initiate file transfers.
 *
 * All endpoints require an authenticated server identity.
 * Unknown/unauthorized servers are rejected by security filters before reaching here.
 */
@RestController
@RequestMapping("/api/v1/transfer")
@RequiredArgsConstructor
@Slf4j
public class FileTransferController {

    private final TransferOrchestrator orchestrator;
    private final TransferJobRepository jobRepository;

    /**
     * Simple health/ping endpoint for connectivity verification.
     */
    @GetMapping("/ping")
    public ResponseEntity<String> ping() {
        return ResponseEntity.ok("File Transfer Service is ONLINE");
    }

    /**
     * Initiate a new file transfer.
     * Requires ROLE_SENDER or ROLE_ADMIN.
     */
    @PostMapping(value = "/initiate", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('SENDER', 'ADMIN')")
    @Timed(value = "transfer.initiate", description = "Time taken to initiate a transfer")
    public ResponseEntity<ApiResponse<TransferJobResponse>> initiateTransfer(
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal String serviceId,
            HttpServletRequest request) throws IOException {

        log.info("[API] Transfer initiated by server='{}' file='{}' size={}",
                serviceId, file.getOriginalFilename(), file.getSize());

        String clientIp = getClientIp(request);
        TransferJob job = orchestrator.initiateTransfer(
                file.getBytes(),
                file.getOriginalFilename(),
                file.getContentType(),
                serviceId,
                clientIp
        );

        return ResponseEntity.accepted()
                .body(ApiResponse.success("Transfer job accepted", toResponse(job)));
    }

    /**
     * SSE stream for real-time transfer progress.
     */
    @GetMapping(value = "/{jobId}/status", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasAnyRole('SENDER', 'ADMIN')")
    public SseEmitter getProgressStream(@PathVariable String jobId) {
        log.debug("[API] SSE progress stream requested for job={}", jobId);
        return orchestrator.registerProgressEmitter(jobId);
    }

    /**
     * Query current state of a job.
     */
    @GetMapping("/{jobId}")
    @PreAuthorize("hasAnyRole('SENDER', 'ADMIN')")
    public ResponseEntity<ApiResponse<TransferJobResponse>> getJobStatus(@PathVariable String jobId) {
        TransferJob job = jobRepository.findByJobId(jobId)
                .orElseThrow(() -> new TransferJobNotFoundException(jobId));
        return ResponseEntity.ok(ApiResponse.success(toResponse(job)));
    }

    /**
     * Cancel an in-flight transfer.
     */
    @PostMapping("/{jobId}/cancel")
    @PreAuthorize("hasAnyRole('SENDER', 'ADMIN')")
    public ResponseEntity<ApiResponse<Void>> cancelTransfer(@PathVariable String jobId) {
        orchestrator.cancelTransfer(jobId);
        return ResponseEntity.ok(ApiResponse.success("Transfer cancelled", null));
    }

    private TransferJobResponse toResponse(TransferJob job) {
        return TransferJobResponse.builder()
                .jobId(job.getJobId())
                .originalFilename(job.getOriginalFilename())
                .fileSizeBytes(job.getFileSizeBytes())
                .totalChunks(job.getTotalChunks())
                .chunksReceived(job.getChunksReceived())
                .progressPercent(job.getProgressPercent())
                .status(job.getStatus())
                .aiClassifiedTag(job.getAiClassifiedTag())
                .anomalyDetected(job.getAnomalyDetected())
                .errorMessage(job.getErrorMessage())
                .createdAt(job.getCreatedAt())
                .updatedAt(job.getUpdatedAt())
                .completedAt(job.getCompletedAt())
                .build();
    }

    private String getClientIp(HttpServletRequest request) {
        String xfwd = request.getHeader("X-Forwarded-For");
        if (xfwd != null && !xfwd.isBlank()) return xfwd.split(",")[0].trim();
        return request.getRemoteAddr();
    }
}
