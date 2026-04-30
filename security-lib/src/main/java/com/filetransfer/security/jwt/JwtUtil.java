package com.filetransfer.security.jwt;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SignatureException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Handles JWT token generation and validation for server-to-server communication.
 * Uses HMAC-SHA512 for symmetric signing (configurable to RS256 for asymmetric).
 *
 * Security enforcement:
 * - Expired tokens → rejected with EXPIRED error
 * - Tampered tokens → rejected with INVALID_SIGNATURE error
 * - Missing required claims → rejected with INVALID_CLAIMS error
 * - Unknown issuers → rejected with UNKNOWN_ISSUER error
 */
@Component
@Slf4j
public class JwtUtil {

    @Value("${security.jwt.secret}")
    private String jwtSecret;

    @Value("${security.jwt.expiry-seconds:3600}")
    private long expirySeconds;

    @Value("${security.jwt.issuer:enterprise-file-transfer}")
    private String issuer;

    private SecretKey getSigningKey() {
        byte[] keyBytes = jwtSecret.getBytes(StandardCharsets.UTF_8);
        return Keys.hmacShaKeyFor(keyBytes);
    }

    /**
     * Generate a JWT token for a known/trusted server.
     *
     * @param serviceId  The unique ID of the server (e.g., "sender-service-prod-01")
     * @param roles      Roles assigned to the server (e.g., ["ROLE_SENDER"])
     */
    public String generateToken(String serviceId, List<String> roles) {
        Instant now = Instant.now();
        Map<String, Object> claims = new HashMap<>();
        claims.put("roles", roles);
        claims.put("type", "server");

        return Jwts.builder()
                .claims(claims)
                .subject(serviceId)
                .issuer(issuer)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(expirySeconds)))
                .signWith(getSigningKey())
                .compact();
    }

    /**
     * Validate a token and return parsed Claims. Throws descriptive exceptions on failure.
     */
    public Claims validateAndExtractClaims(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(getSigningKey())
                    .requireIssuer(issuer)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (ExpiredJwtException e) {
            log.warn("JWT expired: {}", e.getMessage());
            throw new JwtValidationException("JWT token has expired", JwtErrorCode.EXPIRED);
        } catch (SignatureException e) {
            log.error("JWT signature invalid: {}", e.getMessage());
            throw new JwtValidationException("JWT token signature is invalid", JwtErrorCode.INVALID_SIGNATURE);
        } catch (MalformedJwtException e) {
            log.error("JWT malformed: {}", e.getMessage());
            throw new JwtValidationException("JWT token is malformed", JwtErrorCode.MALFORMED);
        } catch (MissingClaimException e) {
            log.warn("JWT missing required claim: {}", e.getMessage());
            throw new JwtValidationException("JWT missing required claim: " + e.getClaimName(), JwtErrorCode.INVALID_CLAIMS);
        } catch (IncorrectClaimException e) {
            log.warn("JWT incorrect issuer: {}", e.getMessage());
            throw new JwtValidationException("JWT from unknown issuer", JwtErrorCode.UNKNOWN_ISSUER);
        } catch (JwtException e) {
            log.error("JWT validation error: {}", e.getMessage());
            throw new JwtValidationException("JWT validation failed: " + e.getMessage(), JwtErrorCode.GENERIC);
        }
    }

    public String extractSubject(String token) {
        return validateAndExtractClaims(token).getSubject();
    }

    @SuppressWarnings("unchecked")
    public List<String> extractRoles(String token) {
        return (List<String>) validateAndExtractClaims(token).get("roles");
    }

    public boolean isTokenValid(String token) {
        try {
            validateAndExtractClaims(token);
            return true;
        } catch (JwtValidationException e) {
            return false;
        }
    }
}
