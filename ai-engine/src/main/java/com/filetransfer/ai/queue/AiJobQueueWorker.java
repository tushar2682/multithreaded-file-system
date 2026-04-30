package com.filetransfer.ai.queue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.filetransfer.ai.repository.AiJobRepository;
import com.filetransfer.ai.service.AiJobProcessor;
import com.filetransfer.core.domain.AiJob;
import com.filetransfer.core.domain.AiJobStatus;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.concurrent.Executor;

@Component
@Slf4j
@RequiredArgsConstructor
public class AiJobQueueWorker {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final AiJobRepository aiJobRepository;
    private final AiJobProcessor aiJobProcessor;
    private final MeterRegistry meterRegistry;

    @Qualifier("aiWorkerExecutor")
    private final Executor aiWorkerExecutor;

    @Value("${ai.queue.key:ai:job-queue}")
    private String queueKey;

    @Value("${ai.queue.max-drain-per-tick:25}")
    private int maxDrainPerTick;

    private Counter dequeuedCounter;
    private Counter completedCounter;
    private Counter failedCounter;

    @jakarta.annotation.PostConstruct
    void initMeters() {
        dequeuedCounter = meterRegistry.counter("ai.jobs.dequeued");
        completedCounter = meterRegistry.counter("ai.jobs.completed");
        failedCounter = meterRegistry.counter("ai.jobs.failed");
    }

    /**
     * Drain a bounded number of queued messages and run them on a worker pool.
     * Runs frequently to keep latency low while avoiding unbounded loops.
     */
    @Scheduled(fixedDelayString = "${ai.queue.poll-delay-ms:250}")
    public void drainQueue() {
        for (int i = 0; i < maxDrainPerTick; i++) {
            String raw = redisTemplate.opsForList().rightPop(queueKey);
            if (raw == null) return;

            dequeuedCounter.increment();
            AiJobMessage msg = parse(raw);
            aiWorkerExecutor.execute(() -> handleMessage(msg));
        }
    }

    private AiJobMessage parse(String raw) {
        try {
            return objectMapper.readValue(raw, AiJobMessage.class);
        } catch (Exception e) {
            // Backward-compatible fallback: treat payload as plain job id
            return new AiJobMessage(raw.trim());
        }
    }

    private void handleMessage(AiJobMessage msg) {
        String transferJobId = msg.transferJobId();

        AiJob job = AiJob.builder()
                .transferJobId(transferJobId)
                .status(AiJobStatus.RUNNING)
                .model("heuristic-v1")
                .build();
        job = aiJobRepository.save(job);

        try {
            String tag = aiJobProcessor.process(transferJobId);
            job.setStatus(AiJobStatus.COMPLETED);
            job.setResultTag(tag);
            job.setCompletedAt(Instant.now());
            aiJobRepository.save(job);
            completedCounter.increment();
            log.info("[AI] Job completed transferJobId={} tag={}", transferJobId, tag);
        } catch (Exception e) {
            job.setStatus(AiJobStatus.FAILED);
            job.setErrorMessage(e.getMessage());
            job.setCompletedAt(Instant.now());
            aiJobRepository.save(job);
            failedCounter.increment();
            log.error("[AI] Job failed transferJobId={} reason={}", transferJobId, e.getMessage(), e);
        }
    }
}

