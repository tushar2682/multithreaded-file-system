package com.filetransfer.security.jwt;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("JwtUtil Tests")
class JwtUtilTest {

    @InjectMocks
    private JwtUtil jwtUtil;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(jwtUtil, "jwtSecret",
            "super-secret-key-minimum-512-bits-long-do-not-use-in-production-please-extend");
        ReflectionTestUtils.setField(jwtUtil, "expirySeconds", 3600L);
        ReflectionTestUtils.setField(jwtUtil, "issuer", "enterprise-file-transfer");
    }

    @Test
    @DisplayName("Generate and validate token for known server")
    void generateToken_validServer_canBeValidated() {
        String token = jwtUtil.generateToken("sender-service-01", List.of("ROLE_SENDER"));
        assertThat(token).isNotBlank();
        assertThat(jwtUtil.isTokenValid(token)).isTrue();
    }

    @Test
    @DisplayName("Extract correct subject from token")
    void extractSubject_generatedToken_returnsServiceId() {
        String token = jwtUtil.generateToken("receiver-service-01", List.of("ROLE_RECEIVER"));
        assertThat(jwtUtil.extractSubject(token)).isEqualTo("receiver-service-01");
    }

    @Test
    @DisplayName("Extract roles from token")
    void extractRoles_returnsCorrectRoles() {
        String token = jwtUtil.generateToken("ai-engine", List.of("ROLE_AI_SERVICE", "ROLE_ADMIN"));
        List<String> roles = jwtUtil.extractRoles(token);
        assertThat(roles).containsExactlyInAnyOrder("ROLE_AI_SERVICE", "ROLE_ADMIN");
    }

    @Test
    @DisplayName("Tampered token is rejected with INVALID_SIGNATURE error")
    void validateToken_tamperedSignature_throwsInvalidSignature() {
        String token = jwtUtil.generateToken("server-x", List.of("ROLE_SENDER"));
        String tampered = token.substring(0, token.lastIndexOf('.') + 1) + "invalidSignature";

        assertThatThrownBy(() -> jwtUtil.validateAndExtractClaims(tampered))
            .isInstanceOf(JwtValidationException.class)
            .satisfies(ex -> {
                JwtValidationException jve = (JwtValidationException) ex;
                // Tampered token → MALFORMED or INVALID_SIGNATURE
                assertThat(jve.getErrorCode()).isIn(JwtErrorCode.INVALID_SIGNATURE, JwtErrorCode.MALFORMED);
            });
    }

    @Test
    @DisplayName("Malformed token string is rejected")
    void validateToken_gibberish_throwsMalformed() {
        assertThatThrownBy(() -> jwtUtil.validateAndExtractClaims("not.a.jwt.token"))
            .isInstanceOf(JwtValidationException.class)
            .satisfies(ex -> {
                JwtValidationException jve = (JwtValidationException) ex;
                assertThat(jve.getErrorCode()).isIn(JwtErrorCode.MALFORMED, JwtErrorCode.GENERIC);
            });
    }

    @Test
    @DisplayName("Expired token is rejected with EXPIRED error code")
    void validateToken_expiredToken_throwsExpired() {
        // Set tiny expiry
        ReflectionTestUtils.setField(jwtUtil, "expirySeconds", -1L);
        String token = jwtUtil.generateToken("old-server", List.of("ROLE_SENDER"));

        // Reset to normal
        ReflectionTestUtils.setField(jwtUtil, "expirySeconds", 3600L);

        assertThatThrownBy(() -> jwtUtil.validateAndExtractClaims(token))
            .isInstanceOf(JwtValidationException.class)
            .satisfies(ex -> {
                JwtValidationException jve = (JwtValidationException) ex;
                assertThat(jve.getErrorCode()).isEqualTo(JwtErrorCode.EXPIRED);
            });
    }

    @Test
    @DisplayName("isTokenValid returns false for garbage input, no exception")
    void isTokenValid_garbageInput_returnsFalse() {
        assertThat(jwtUtil.isTokenValid("garbage")).isFalse();
        assertThat(jwtUtil.isTokenValid("")).isFalse();
    }
}
