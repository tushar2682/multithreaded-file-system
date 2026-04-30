package com.filetransfer.receiver.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * Redis-backed deduplication service.
 *
 * Uses Redis SET with TTL to track seen chunk and job IDs.
 * A second request with the same key is rejected as duplicate.
 *
 * TTL = 24 hours (configurable). Ensures we don't block
 * legitimate re-transfers after the window expires.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class DeduplicationService {

    private final StringRedisTemplate redisTemplate;

    private static final String KEY_PREFIX = "seen:";
    private static final Duration TTL = Duration.ofHours(24);

    /**
     * Returns true if this key (chunk or job) was already seen.
     */
    public boolean isDuplicate(String key) {
        Boolean exists = redisTemplate.hasKey(KEY_PREFIX + key);
        return Boolean.TRUE.equals(exists);
    }

    /**
     * Mark this key as seen (idempotent).
     */
    public void markSeen(String key) {
        redisTemplate.opsForValue().set(KEY_PREFIX + key, "1", TTL);
    }

    /**
     * Manual clear (admin use).
     */
    public void clear(String key) {
        redisTemplate.delete(KEY_PREFIX + key);
        log.info("Cleared dedup key: {}", key);
    }
}
