package com.filetransfer.ai.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Statistical anomaly detection for transfer rates.
 *
 * Algorithm: Welford's online algorithm for rolling mean + variance.
 * A transfer is flagged anomalous if its rate deviates more than 2σ
 * from the running baseline for that server.
 *
 * Anomalies are published to Redis pub/sub for downstream alerting.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class AnomalyDetectionService {

    private final StringRedisTemplate redisTemplate;

    private static final String ANOMALY_CHANNEL = "anomaly:events";
    private static final double SIGMA_THRESHOLD = 2.0;

    // Per-server Welford state
    private final ConcurrentHashMap<String, WelfordState> serverStats = new ConcurrentHashMap<>();

    /**
     * Record a completed transfer and evaluate whether it's anomalous.
     *
     * @param serverId     Authenticated server identity
     * @param fileSizeBytes File size
     * @param durationMs   Transfer duration in milliseconds
     * @return true if transfer is flagged as anomalous
     */
    public boolean evaluateTransfer(String serverId, long fileSizeBytes, long durationMs) {
        if (durationMs <= 0) return false;
        double rateMbps = (fileSizeBytes / 1024.0 / 1024.0) / (durationMs / 1000.0);

        WelfordState state = serverStats.computeIfAbsent(serverId, k -> new WelfordState());
        state.update(rateMbps);

        if (state.getCount() < 5) {
            // Not enough data yet to make a judgment
            return false;
        }

        double mean = state.getMean();
        double stddev = state.getStddev();
        double zScore = stddev > 0 ? Math.abs(rateMbps - mean) / stddev : 0;

        boolean anomalous = zScore > SIGMA_THRESHOLD;
        if (anomalous) {
            log.warn("[AI-ANOMALY] Anomalous transfer: server={} rate={}Mbps mean={}Mbps z={}",
                    serverId, String.format("%.2f", rateMbps),
                    String.format("%.2f", mean), String.format("%.2f", zScore));
            publishAnomaly(serverId, rateMbps, mean, zScore);
        }
        return anomalous;
    }

    private void publishAnomaly(String serverId, double rate, double mean, double zScore) {
        String payload = String.format(
            "{\"serverId\":\"%s\",\"rateMbps\":%.2f,\"baselineMbps\":%.2f,\"zScore\":%.2f,\"ts\":\"%s\"}",
            serverId, rate, mean, zScore, Instant.now());
        redisTemplate.convertAndSend(ANOMALY_CHANNEL, payload);
    }

    // Welford's online algorithm for mean + variance
    private static class WelfordState {
        private final AtomicLong count = new AtomicLong(0);
        private volatile double mean = 0;
        private volatile double m2 = 0;

        synchronized void update(double value) {
            long n = count.incrementAndGet();
            double delta = value - mean;
            mean += delta / n;
            double delta2 = value - mean;
            m2 += delta * delta2;
        }

        double getMean() { return mean; }
        long getCount() { return count.get(); }
        double getStddev() {
            long n = count.get();
            return n < 2 ? 0 : Math.sqrt(m2 / (n - 1));
        }
    }
}
