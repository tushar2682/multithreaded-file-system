package com.filetransfer.sender.service;

import com.filetransfer.core.domain.TransferJob;
import com.filetransfer.core.domain.TransferStatus;
import com.filetransfer.core.dto.ChunkData;
import com.filetransfer.core.exception.TransferJobNotFoundException;
import com.filetransfer.core.util.ChecksumUtil;
import com.filetransfer.core.util.ChunkingUtil;
import com.filetransfer.sender.repository.TransferJobRepository;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Core transfer orchestrator.
 *
 * Flow:
 * 1. Split file into chunks
 * 2. Submit all chunks to thread pool (parallel upload)
 * 3. Track progress and emit SSE events
 * 4. On completion → send finalize signal to receiver
 * 5. On failure → exponential backoff retry (Resilience4j)
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class TransferOrchestrator {

    private final TransferJobRepository jobRepository;
    private final RestTemplate restTemplate;
    @Qualifier("transferExecutor")
    private final java.util.concurrent.Executor transferExecutor;

    @Value("${transfer.receiver-base-url}")
    private String receiverBaseUrl;

    @Value("${transfer.authorization-header}")
    private String serviceToken;  // This service's own JWT for authenticating to receiver

    // Active SSE emitters keyed by jobId
    private final Map<String, SseEmitter> emitters = new ConcurrentHashMap<>();

    /**
     * Initiate a new transfer job from raw file bytes.
     */
    @Transactional
    public TransferJob initiateTransfer(byte[] fileBytes, String originalFilename,
                                        String contentType, String senderServiceId,
                                        String sourceIp) {
        int chunkSize = ChunkingUtil.adaptiveChunkSize(fileBytes.length);
        int totalChunks = ChunkingUtil.calculateTotalChunks(fileBytes.length, chunkSize);
        String fileChecksum = ChecksumUtil.computeChecksum(fileBytes);
        String jobId = UUID.randomUUID().toString();

        TransferJob job = TransferJob.builder()
                .jobId(jobId)
                .originalFilename(originalFilename)
                .fileSizeBytes((long) fileBytes.length)
                .totalChunks(totalChunks)
                .chunkSizeBytes(chunkSize)
                .fileChecksum(fileChecksum)
                .contentType(contentType)
                .senderServiceId(senderServiceId)
                .receiverServiceId("receiver-service")
                .destinationUrl(receiverBaseUrl + "/api/v1/receive/chunk")
                .sourceIp(sourceIp)
                .status(TransferStatus.PENDING)
                .build();

        jobRepository.save(job);
        log.info("[TRANSFER] Job created: jobId={} file='{}' size={} chunks={}",
                jobId, originalFilename, fileBytes.length, totalChunks);

        // Trigger async chunked upload
        executeTransferAsync(job, fileBytes);
        return job;
    }

    private void executeTransferAsync(TransferJob job, byte[] fileBytes) {
        CompletableFuture.runAsync(() -> {
            try {
                updateStatus(job.getJobId(), TransferStatus.IN_PROGRESS);
                List<ChunkData> chunks = ChunkingUtil.split(fileBytes, job.getJobId(), job.getChunkSizeBytes());
                AtomicInteger successCount = new AtomicInteger(0);

                List<CompletableFuture<Void>> futures = chunks.stream()
                        .map(chunk -> CompletableFuture.runAsync(
                                () -> uploadChunkWithRetry(chunk, job.getJobId(), successCount),
                                transferExecutor))
                        .toList();

                // Wait for all chunks
                CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();

                if (successCount.get() == job.getTotalChunks()) {
                    finalizeTransfer(job);
                } else {
                    updateStatus(job.getJobId(), TransferStatus.FAILED);
                    emitProgress(job.getJobId(), "FAILED", 0);
                    log.error("[TRANSFER] Job {} failed: only {}/{} chunks succeeded",
                            job.getJobId(), successCount.get(), job.getTotalChunks());
                }
            } catch (Exception e) {
                log.error("[TRANSFER] Job {} threw exception: {}", job.getJobId(), e.getMessage(), e);
                updateStatus(job.getJobId(), TransferStatus.FAILED);
            }
        }, transferExecutor);
    }

    @Retry(name = "chunkUpload", fallbackMethod = "chunkUploadFallback")
    private void uploadChunkWithRetry(ChunkData chunk, String jobId, AtomicInteger successCount) {
        log.debug("[CHUNK] Uploading chunk {}/{} for job {}", chunk.getChunkIndex() + 1, chunk.getTotalChunks(), jobId);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.set("Authorization", "Bearer " + serviceToken);
        headers.set("X-Job-Id", jobId);
        headers.set("X-Chunk-Index", String.valueOf(chunk.getChunkIndex()));
        headers.set("X-Total-Chunks", String.valueOf(chunk.getTotalChunks()));
        headers.set("X-Chunk-Checksum", chunk.getChunkChecksum());

        HttpEntity<byte[]> entity = new HttpEntity<>(chunk.getData(), headers);
        ResponseEntity<String> response = restTemplate.postForEntity(
                receiverBaseUrl + "/api/v1/receive/chunk", entity, String.class);

        if (response.getStatusCode().is2xxSuccessful()) {
            int count = successCount.incrementAndGet();
            int pct = (int) ((count * 100.0) / chunk.getTotalChunks());
            emitProgress(jobId, "IN_PROGRESS", pct);
        } else {
            throw new RuntimeException("Chunk upload returned: " + response.getStatusCode());
        }
    }

    private void chunkUploadFallback(ChunkData chunk, String jobId, AtomicInteger successCount, Throwable t) {
        log.error("[CHUNK] Permanent failure for chunk {} of job {}: {}", chunk.getChunkIndex(), jobId, t.getMessage());
    }

    private void finalizeTransfer(TransferJob job) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set("Authorization", "Bearer " + serviceToken);
            headers.set("X-Total-Chunks", String.valueOf(job.getTotalChunks()));
            headers.set("X-Expected-Checksum", job.getFileChecksum());
            restTemplate.exchange(
                    receiverBaseUrl + "/api/v1/receive/finalize/" + job.getJobId(),
                    HttpMethod.POST, new HttpEntity<>(headers), Void.class);

            jobRepository.findByJobId(job.getJobId()).ifPresent(j -> {
                j.setStatus(TransferStatus.COMPLETED);
                j.setCompletedAt(Instant.now());
                jobRepository.save(j);
            });
            emitProgress(job.getJobId(), "COMPLETED", 100);
            log.info("[TRANSFER] Job {} COMPLETED successfully", job.getJobId());

        } catch (Exception e) {
            // Finalization failed on receiver side (checksum mismatch, server error, etc.)
            // Mark the job FAILED immediately so it never stays stuck in IN_PROGRESS
            log.error("[TRANSFER] Finalization FAILED for job={}: {}", job.getJobId(), e.getMessage(), e);
            jobRepository.findByJobId(job.getJobId()).ifPresent(j -> {
                j.setStatus(TransferStatus.FAILED);
                j.setErrorMessage("Finalization failed: " + e.getMessage());
                jobRepository.save(j);
            });
            emitProgress(job.getJobId(), "FAILED", -1);
        }
    }

    /**
     * Register an SSE emitter for live progress updates.
     */
    public SseEmitter registerProgressEmitter(String jobId) {
        jobRepository.findByJobId(jobId)
                .orElseThrow(() -> new TransferJobNotFoundException(jobId));
        SseEmitter emitter = new SseEmitter(Long.MAX_VALUE);
        emitters.put(jobId, emitter);
        emitter.onCompletion(() -> emitters.remove(jobId));
        emitter.onTimeout(() -> emitters.remove(jobId));
        return emitter;
    }

    private void emitProgress(String jobId, String status, int pct) {
        SseEmitter emitter = emitters.get(jobId);
        if (emitter != null) {
            try {
                emitter.send(SseEmitter.event()
                        .name("progress")
                        .data(Map.of("jobId", jobId, "status", status, "progressPercent", pct)));
                if ("COMPLETED".equals(status) || "FAILED".equals(status)) {
                    emitter.complete();
                }
            } catch (Exception e) {
                emitters.remove(jobId);
            }
        }
    }

    @Transactional
    public void cancelTransfer(String jobId) {
        TransferJob job = jobRepository.findByJobId(jobId)
                .orElseThrow(() -> new TransferJobNotFoundException(jobId));
        if (job.isComplete() || job.isFailed()) {
            throw new IllegalStateException("Cannot cancel job in status: " + job.getStatus());
        }
        job.setStatus(TransferStatus.CANCELLED);
        jobRepository.save(job);
        emitProgress(jobId, "CANCELLED", -1);
        log.info("[TRANSFER] Job {} cancelled", jobId);
    }

    private void updateStatus(String jobId, TransferStatus status) {
        jobRepository.updateStatus(jobId, status);
    }
}
