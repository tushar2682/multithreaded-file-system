package com.filetransfer.core.util;

import com.filetransfer.core.exception.ChecksumException;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Utility for computing and verifying SHA-256 checksums.
 * All methods are stateless and thread-safe.
 */
@UtilityClass
@Slf4j
public class ChecksumUtil {

    private static final String ALGORITHM = "SHA-256";
    private static final int BUFFER_SIZE = 8192;

    /**
     * Compute SHA-256 of a byte array.
     */
    public static String computeChecksum(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance(ALGORITHM);
            byte[] hash = digest.digest(data);
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new ChecksumException("SHA-256 algorithm not available", e);
        }
    }

    /**
     * Compute SHA-256 of an InputStream efficiently (streaming, no heap copy).
     */
    public static String computeChecksum(InputStream inputStream) {
        try {
            MessageDigest digest = MessageDigest.getInstance(ALGORITHM);
            try (DigestInputStream dis = new DigestInputStream(inputStream, digest)) {
                byte[] buffer = new byte[BUFFER_SIZE];
                while (dis.read(buffer) != -1) {
                    // digest updated by DigestInputStream
                }
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new ChecksumException("SHA-256 algorithm not available", e);
        } catch (IOException e) {
            throw new ChecksumException("Failed to read stream for checksum", e);
        }
    }

    /**
     * Compute SHA-256 of a file on disk.
     */
    public static String computeChecksum(Path filePath) {
        try (InputStream is = Files.newInputStream(filePath)) {
            return computeChecksum(is);
        } catch (IOException e) {
            throw new ChecksumException("Failed to read file for checksum: " + filePath, e);
        }
    }

    /**
     * Verify that the actual checksum of data matches the expected value.
     * Throws ChecksumException on mismatch — this is an integrity violation.
     */
    public static void verify(byte[] data, String expectedChecksum) {
        String actual = computeChecksum(data);
        if (!actual.equalsIgnoreCase(expectedChecksum)) {
            log.error("Checksum mismatch! Expected={} Actual={}", expectedChecksum, actual);
            throw new ChecksumException(
                    "Checksum mismatch: expected [" + expectedChecksum + "] but got [" + actual + "]");
        }
    }

    /**
     * Verify a file's checksum against expected value.
     */
    public static void verify(Path filePath, String expectedChecksum) {
        String actual = computeChecksum(filePath);
        if (!actual.equalsIgnoreCase(expectedChecksum)) {
            log.error("File checksum mismatch for {}: Expected={} Actual={}", filePath, expectedChecksum, actual);
            throw new ChecksumException(
                    "File checksum mismatch for " + filePath.getFileName() +
                    ": expected [" + expectedChecksum + "] but got [" + actual + "]");
        }
    }

    /**
     * Returns true if checksum matches, false otherwise (no exception).
     */
    public static boolean matches(byte[] data, String expectedChecksum) {
        return computeChecksum(data).equalsIgnoreCase(expectedChecksum);
    }
}
