package com.filetransfer.ai.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("AnomalyDetectionService Tests")
class AnomalyDetectionServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOps;

    @InjectMocks
    private AnomalyDetectionService anomalyDetectionService;

    @Test
    @DisplayName("Normal transfer within 2σ is NOT flagged as anomaly")
    void evaluate_normalRate_notAnomalous() {
        // Feed 10 baseline transfers at ~10 MB/s
        String serverId = "server-normal";
        for (int i = 0; i < 10; i++) {
            // 10MB in 1000ms = 10 MB/s
            anomalyDetectionService.evaluateTransfer(serverId, 10 * 1024 * 1024, 1000);
        }
        // Same rate again → should NOT be anomalous
        boolean result = anomalyDetectionService.evaluateTransfer(serverId, 10 * 1024 * 1024, 1000);
        assertThat(result).isFalse();
    }

    @Test
    @DisplayName("Returns false for fewer than 5 observations (insufficient baseline)")
    void evaluate_fewObservations_notFlagged() {
        boolean result = anomalyDetectionService.evaluateTransfer(
            "new-server", 100 * 1024 * 1024, 500);
        assertThat(result).isFalse();  // < 5 samples, can't judge
    }

    @Test
    @DisplayName("Zero-duration transfer doesn't crash, returns false")
    void evaluate_zeroDuration_returnsFalse() {
        boolean result = anomalyDetectionService.evaluateTransfer("server-x", 1024, 0);
        assertThat(result).isFalse();
    }

    @Test
    @DisplayName("Extreme spike after baseline IS flagged as anomalous")
    void evaluate_extremeSpike_isAnomalous() {
        when(redisTemplate.convertAndSend(anyString(), anyString())).thenReturn(1L);
        String serverId = "server-spike";
        // Establish consistent baseline: 1 MB in 1000ms = 1 MB/s
        for (int i = 0; i < 10; i++) {
            anomalyDetectionService.evaluateTransfer(serverId, 1024 * 1024, 1000);
        }
        // Now inject 500MB in 1ms → massive spike ~500,000 MB/s
        boolean anomalous = anomalyDetectionService.evaluateTransfer(serverId, 500 * 1024 * 1024, 1);
        assertThat(anomalous).isTrue();
        verify(redisTemplate).convertAndSend(anyString(), anyString());
    }
}
