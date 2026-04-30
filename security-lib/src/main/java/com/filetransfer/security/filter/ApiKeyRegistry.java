package com.filetransfer.security.filter;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registry of valid API keys, backed by Redis.
 *
 * Key format in Redis:
 *   apikey:<hashed_key> → "serverId:role1,role2"
 *
 * API keys are stored as SHA-256 hashes in Redis to avoid
 * storing plaintext secrets at rest.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class ApiKeyRegistry {

    private final StringRedisTemplate redisTemplate;

    private static final String KEY_PREFIX = "apikey:";

    /**
     * Optional static keys for local/dev bootstrap when Redis has no key yet.
     * Format:
     * security.static-api-keys=rawKey|serverId|ROLE_SENDER,ROLE_ADMIN;rawKey2|server2|ROLE_AI_SERVICE
     */
    @Value("${security.static-api-keys:}")
    private String staticApiKeysConfig;

    private final Map<String, ServerInfo> staticApiKeys = new ConcurrentHashMap<>();
    private volatile boolean staticLoaded = false;

    /**
     * Look up server info by raw API key (hashed before Redis lookup).
     * Returns null if key is not registered.
     */
    public ServerInfo lookup(String rawApiKey) {
        loadStaticKeysIfNeeded();

        String hashed = hashApiKey(rawApiKey);
        String value = redisTemplate.opsForValue().get(KEY_PREFIX + hashed);
        if (value == null) {
            return staticApiKeys.get(rawApiKey);
        }

        String[] parts = value.split(":", 2);
        if (parts.length < 2) return null;

        String serverId = parts[0];
        List<String> roles = Arrays.asList(parts[1].split(","));
        return new ServerInfo(serverId, roles);
    }

    /**
     * Register an API key in Redis.
     */
    public void register(String rawApiKey, String serverId, List<String> roles) {
        loadStaticKeysIfNeeded();
        String hashed = hashApiKey(rawApiKey);
        String value = serverId + ":" + String.join(",", roles);
        redisTemplate.opsForValue().set(KEY_PREFIX + hashed, value);
        log.info("Registered API key for server: {}", serverId);
    }

    /**
     * Revoke an API key (instant blocking of that server).
     */
    public void revoke(String rawApiKey) {
        loadStaticKeysIfNeeded();
        String hashed = hashApiKey(rawApiKey);
        Boolean deleted = redisTemplate.delete(KEY_PREFIX + hashed);
        staticApiKeys.remove(rawApiKey);
        log.info("Revoked API key (deleted={})", deleted);
    }

    private void loadStaticKeysIfNeeded() {
        if (staticLoaded) return;
        synchronized (this) {
            if (staticLoaded) return;
            if (staticApiKeysConfig == null || staticApiKeysConfig.isBlank()) {
                staticLoaded = true;
                return;
            }

            String[] entries = staticApiKeysConfig.split(";");
            for (String entry : entries) {
                String trimmed = entry.trim();
                if (trimmed.isBlank()) continue;

                String[] parts = trimmed.split("\\|", 3);
                if (parts.length < 3) {
                    log.warn("Skipping invalid static API key entry: {}", trimmed);
                    continue;
                }
                String rawKey = parts[0].trim();
                String serverId = parts[1].trim();
                List<String> roles = Arrays.stream(parts[2].split(","))
                        .map(String::trim)
                        .filter(s -> !s.isBlank())
                        .toList();
                staticApiKeys.put(rawKey, new ServerInfo(serverId, roles));
            }
            staticLoaded = true;
            log.info("Loaded {} static API key entries", staticApiKeys.size());
        }
    }

    private String hashApiKey(String rawKey) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(rawKey.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(hash);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }

    public record ServerInfo(String serverId, List<String> roles) {}
}
