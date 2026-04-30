package com.filetransfer.ai.api;

import com.filetransfer.ai.repository.AiJobRepository;
import com.filetransfer.core.domain.AiJob;
import com.filetransfer.core.dto.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/ai")
@RequiredArgsConstructor
public class AiJobController {

    private final AiJobRepository aiJobRepository;

    @GetMapping("/jobs/{transferJobId}")
    @PreAuthorize("hasAnyRole('ADMIN','AI_SERVICE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> latestJobForTransfer(@PathVariable String transferJobId) {
        return aiJobRepository.findFirstByTransferJobIdOrderByCreatedAtDesc(transferJobId)
                .map(this::toResponse)
                .orElseGet(() -> ResponseEntity.status(404)
                        .body(ApiResponse.error("No AI job found for transfer job: " + transferJobId, "AI_JOB_NOT_FOUND")));
    }

    private ResponseEntity<ApiResponse<Map<String, Object>>> toResponse(AiJob job) {
        return ResponseEntity.ok(ApiResponse.success("OK", Map.of(
                "aiJobId", job.getAiJobId(),
                "transferJobId", job.getTransferJobId(),
                "status", job.getStatus().name(),
                "model", job.getModel(),
                "resultTag", job.getResultTag(),
                "errorMessage", job.getErrorMessage(),
                "createdAt", job.getCreatedAt(),
                "updatedAt", job.getUpdatedAt(),
                "completedAt", job.getCompletedAt()
        )));
    }
}

