package com.filetransfer.security.ratelimit;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Refill;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-server-identity rate limiter using Bucket4j (in-memory token bucket).
 *
 * Each unique server ID gets its own token bucket. Tokens are replenished
 * at a configurable rate. If a server exhausts its tokens, it is blocked
 * until the bucket refills.
 *
 * For production, this should be backed by Redis for distributed limiting.
 */
@Service
@Slf4j
public class RateLimitService {

    private final StringRedisTemplate redisTemplate;

    public RateLimitService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Value("${security.rate-limit.requests-per-second:50}")
    private int requestsPerSecond;

    @Value("${security.rate-limit.capacity:100}")
    private int capacity;

    // Per server-ID buckets kept in memory (use Redis-backed for multi-instance)
    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    /**
     * Try to consume one token for the given server ID.
     * Returns true → allowed. Returns false → rate limit exceeded.
     */
    public boolean tryConsume(String serverId) {
        // Prefer Redis when available (distributed limiting)
        if (redisTemplate != null) {
            return tryConsumeRedisFixedWindow(serverId);
        }

        Bucket bucket = buckets.computeIfAbsent(serverId, this::newBucket);
        boolean allowed = bucket.tryConsume(1);
        if (!allowed) {
            log.warn("[RATE-LIMIT] Server '{}' exceeded rate limit ({} req/s)", serverId, requestsPerSecond);
        }
        return allowed;
    }

    /**
     * Returns estimated wait time in seconds until the next token is available.
     */
    public long getWaitTimeSeconds(String serverId) {
        if (redisTemplate != null) {
            String key = redisKey(serverId);
            Long ttl = redisTemplate.getExpire(key);
            if (ttl == null || ttl < 0) return 1;
            return ttl;
        }

        Bucket bucket = buckets.get(serverId);
        if (bucket == null) return 0;
        var probe = bucket.estimateAbilityToConsume(1);
        return probe.getNanosToWaitForRefill() / 1_000_000_000L;
    }

    private Bucket newBucket(String serverId) {
        Bandwidth limit = Bandwidth.classic(
                capacity,
                Refill.intervally(requestsPerSecond, Duration.ofSeconds(1))
        );
        log.debug("Created rate limit bucket for server '{}': capacity={}, refill={}/s",
                serverId, capacity, requestsPerSecond);
        return Bucket.builder().addLimit(limit).build();
    }

    private boolean tryConsumeRedisFixedWindow(String serverId) {
        String key = redisKey(serverId);
        Long count = redisTemplate.opsForValue().increment(key);
        if (count == null) return true;

        if (count == 1) {
            // First hit in this window: set expiry slightly > 1s to avoid edge races
            redisTemplate.expire(key, Duration.ofSeconds(2));
        }

        boolean allowed = count <= requestsPerSecond;
        if (!allowed) {
            log.warn("[RATE-LIMIT] Server '{}' exceeded Redis rate limit ({} req/s)", serverId, requestsPerSecond);
        }
        return allowed;
    }

    private String redisKey(String serverId) {
        long epochSecond = System.currentTimeMillis() / 1000L;
        return "ratelimit:" + serverId + ":" + epochSecond;
    }

    /**
     * Reset a server's bucket (admin action, e.g., after a known burst window).
     */
    public void reset(String serverId) {
        buckets.remove(serverId);
        log.info("Rate limit bucket reset for server: {}", serverId);
    }
}
