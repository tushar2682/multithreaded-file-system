package com.filetransfer.receiver.service;

import com.filetransfer.core.exception.ChecksumException;
import com.filetransfer.core.exception.DuplicateTransferException;
import com.filetransfer.core.util.ChecksumUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.file.*;
import java.util.Comparator;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Receives file chunks and assembles them back into a complete file.
 *
 * Thread-safety:
 * - Per-job locks ensure concurrent chunks for the same job are written safely
 * - Atomic counters track received chunks
 *
 * Sequence:
 * 1. receiveChunk() → save chunk bytes to temp directory
 * 2. When all chunks received, finalize() → merge + checksum verify + move to storage
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class AssemblyService {

    private final DeduplicationService deduplicationService;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Value("${receiver.temp-dir:/tmp/file-transfer/chunks}")
    private String tempDir;

    @Value("${receiver.storage-dir:/tmp/file-transfer/storage}")
    private String storageDir;

    @Value("${ai.queue.key:ai:job-queue}")
    private String aiQueueKey;

    // Per-job lock to serialize chunk writes
    private final ConcurrentHashMap<String, ReentrantLock> jobLocks = new ConcurrentHashMap<>();

    /**
     * Receive and persist a single chunk to disk.
     */
    public void receiveChunk(String jobId, int chunkIndex, int totalChunks,
                              String expectedChecksum, byte[] data) {
        // Deduplicate this chunk
        String chunkKey = jobId + "_chunk_" + chunkIndex;
        if (deduplicationService.isDuplicate(chunkKey)) {
            log.warn("[RECEIVER] Duplicate chunk ignored: job={} chunk={}", jobId, chunkIndex);
            return;
        }

        // Verify chunk integrity
        ChecksumUtil.verify(data, expectedChecksum);

        ReentrantLock lock = jobLocks.computeIfAbsent(jobId, k -> new ReentrantLock());
        lock.lock();
        try {
            Path chunkPath = getChunkPath(jobId, chunkIndex);
            Files.createDirectories(chunkPath.getParent());
            Files.write(chunkPath, data, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            deduplicationService.markSeen(chunkKey);
            log.debug("[RECEIVER] Chunk saved: job={} chunk={}/{}", jobId, chunkIndex + 1, totalChunks);
        } catch (IOException e) {
            throw new RuntimeException("Failed to persist chunk " + chunkIndex + " for job " + jobId, e);
        } finally {
            lock.unlock();
        }
    }

    /**
     * Finalize assembly: merge all chunks into a temp file, verify full checksum,
     * then ATOMICALLY rename to final storage path.
     *
     * Failure safety:
     * - Writes to a `.tmp` file first — never touches the final path until verified.
     * - On ANY failure (missing chunk, checksum mismatch, I/O error):
     *     → temp file is deleted (no corrupt files left in storage)
     *     → chunks are cleaned up
     *     → exception propagates → job marked FAILED by orchestrator
     */
    public Path finalizeAssembly(String jobId, int totalChunks, String expectedFileChecksum) {
        log.info("[RECEIVER] Finalizing job={} totalChunks={}", jobId, totalChunks);

        Path outputDir = Path.of(storageDir);
        Path tempFile = null;

        try {
            Files.createDirectories(outputDir);

            // Write to a temp file first — atomic swap happens only after verify
            tempFile = outputDir.resolve(jobId + "_assembled.tmp");

            try (OutputStream out = new BufferedOutputStream(
                    new FileOutputStream(tempFile.toFile()))) {
                for (int i = 0; i < totalChunks; i++) {
                    Path chunkPath = getChunkPath(jobId, i);
                    if (!Files.exists(chunkPath)) {
                        throw new IllegalStateException(
                            "Missing chunk " + i + " for job " + jobId +
                            " — cannot assemble partial file.");
                    }
                    out.write(Files.readAllBytes(chunkPath));
                }
            }

            // Verify integrity BEFORE promoting to final storage
            log.info("[RECEIVER] Verifying assembled file checksum for job={}", jobId);
            ChecksumUtil.verify(tempFile, expectedFileChecksum);

            // Atomic rename: only now does a valid file appear in storage
            Path finalPath = outputDir.resolve(jobId + "_assembled");
            Files.move(tempFile, finalPath, StandardCopyOption.ATOMIC_MOVE);
            tempFile = null;  // Ownership transferred — don't delete on cleanup

            enqueueAiJob(jobId);

            cleanupChunks(jobId, totalChunks);
            jobLocks.remove(jobId);

            log.info("[RECEIVER] Assembly COMPLETE for job={} file={}", jobId, finalPath);
            return finalPath;

        } catch (ChecksumException e) {
            log.error("[INTEGRITY] Assembly checksum FAILED for job={}: {}", jobId, e.getMessage());
            safeDelete(tempFile);
            cleanupChunksSilently(jobId, totalChunks);
            jobLocks.remove(jobId);
            throw e;  // Propagates → 422 UNPROCESSABLE_ENTITY

        } catch (Exception e) {
            log.error("[RECEIVER] Finalization FAILED for job={}: {}", jobId, e.getMessage(), e);
            safeDelete(tempFile);
            cleanupChunksSilently(jobId, totalChunks);
            jobLocks.remove(jobId);
            throw new RuntimeException("File assembly failed for job: " + jobId, e);
        }
    }

    private void safeDelete(Path path) {
        if (path != null) {
            try { Files.deleteIfExists(path); } catch (IOException ignored) {}
        }
    }

    private void cleanupChunksSilently(String jobId, int totalChunks) {
        try { cleanupChunks(jobId, totalChunks); } catch (Exception ignored) {}
    }

    private Path getChunkPath(String jobId, int chunkIndex) {
        return Path.of(tempDir, jobId, String.format("chunk_%06d", chunkIndex));
    }

    private void cleanupChunks(String jobId, int totalChunks) throws IOException {
        Path jobDir = Path.of(tempDir, jobId);
        if (Files.exists(jobDir)) {
            Files.walk(jobDir)
                 .sorted(Comparator.reverseOrder())
                 .forEach(p -> { try { Files.delete(p); } catch (IOException ignored) {} });
        }
    }

    private void enqueueAiJob(String jobId) {
        try {
            String payload = objectMapper.writeValueAsString(java.util.Map.of("transferJobId", jobId));
            redisTemplate.opsForList().leftPush(aiQueueKey, payload);
            log.info("[RECEIVER] Enqueued AI job transferJobId={} queue={}", jobId, aiQueueKey);
        } catch (Exception e) {
            // Transfer is already complete; AI is best-effort. Monitoring should alert on failures.
            log.error("[RECEIVER] Failed to enqueue AI job for transferJobId={}: {}", jobId, e.getMessage(), e);
        }
    }
}
