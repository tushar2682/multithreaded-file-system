package com.filetransfer.core.util;

import com.filetransfer.core.exception.ChecksumException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.*;

@DisplayName("ChecksumUtil Tests")
class ChecksumUtilTest {

    @Test
    @DisplayName("Computes correct SHA-256 for known value")
    void compute_knownValue_returnsCorrectHash() {
        byte[] data = "hello".getBytes();
        String hash = ChecksumUtil.computeChecksum(data);
        // Known SHA-256 of "hello"
        assertThat(hash).isEqualToIgnoringCase(
            "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824");
    }

    @Test
    @DisplayName("Verify passes when checksum matches")
    void verify_matchingChecksum_noException() {
        byte[] data = "test data".getBytes();
        String checksum = ChecksumUtil.computeChecksum(data);
        assertThatNoException().isThrownBy(() -> ChecksumUtil.verify(data, checksum));
    }

    @Test
    @DisplayName("Verify throws on mismatched checksum (integrity violation)")
    void verify_mismatch_throwsChecksumException() {
        byte[] data = "original".getBytes();
        byte[] tampered = "tampered".getBytes();
        String originalChecksum = ChecksumUtil.computeChecksum(data);
        assertThatThrownBy(() -> ChecksumUtil.verify(tampered, originalChecksum))
            .isInstanceOf(ChecksumException.class)
            .hasMessageContaining("Checksum mismatch");
    }

    @Test
    @DisplayName("matches() returns false for different data, no exception")
    void matches_differentData_returnsFalse() {
        assertThat(ChecksumUtil.matches("a".getBytes(), "wrong-hash")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "a", "multithreaded transfer system"})
    @DisplayName("Hash is deterministic for the same input")
    void compute_deterministic(String input) {
        byte[] data = input.getBytes();
        String h1 = ChecksumUtil.computeChecksum(data);
        String h2 = ChecksumUtil.computeChecksum(data);
        assertThat(h1).isEqualTo(h2);
    }
}
