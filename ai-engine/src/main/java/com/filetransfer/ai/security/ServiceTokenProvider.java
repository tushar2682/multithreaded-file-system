package com.filetransfer.ai.security;

import com.filetransfer.core.dto.ApiResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

@Component
@Slf4j
@RequiredArgsConstructor
public class ServiceTokenProvider {

    private final RestTemplate restTemplate;

    @Value("${ai.auth.sender-base-url}")
    private String senderBaseUrl;

    @Value("${ai.auth.client-id}")
    private String clientId;

    @Value("${ai.auth.client-secret}")
    private String clientSecret;

    private final AtomicReference<CachedToken> cached = new AtomicReference<>();

    /**
     * Returns a JWT for calling internal services. Fetches from sender-service auth endpoint if missing/expired.
     */
    public String getOrFetchToken() {
        CachedToken current = cached.get();
        if (current != null && !current.isExpiredSoon()) {
            return current.token();
        }

        String token = fetchToken();
        // sender tokens are configured for 3600s; refresh proactively at ~5 minutes
        cached.set(new CachedToken(token, Instant.now().plusSeconds(55 * 60)));
        return token;
    }

    private String fetchToken() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        Map<String, String> req = Map.of(
                "clientId", clientId,
                "secret", clientSecret
        );

        ResponseEntity<ApiResponse> resp = restTemplate.postForEntity(
                senderBaseUrl + "/api/v1/auth/token",
                new HttpEntity<>(req, headers),
                ApiResponse.class
        );

        if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null || !resp.getBody().isSuccess()) {
            throw new IllegalStateException("Failed to fetch service token from sender-service: status=" + resp.getStatusCode());
        }

        Object dataObj = resp.getBody().getData();
        if (!(dataObj instanceof Map<?, ?> data)) {
            throw new IllegalStateException("Unexpected token response shape from sender-service");
        }

        Object token = data.get("token");
        if (!(token instanceof String s) || s.isBlank()) {
            throw new IllegalStateException("sender-service token response missing 'token'");
        }

        log.info("[AI] Fetched service token for clientId={}", clientId);
        return s;
    }

    private record CachedToken(String token, Instant expiresAt) {
        boolean isExpiredSoon() {
            return Instant.now().isAfter(expiresAt.minusSeconds(30));
        }
    }
}

