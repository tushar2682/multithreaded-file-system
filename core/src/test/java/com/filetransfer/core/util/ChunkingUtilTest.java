package com.filetransfer.core.util;

import com.filetransfer.core.dto.ChunkData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

@DisplayName("ChunkingUtil Tests")
class ChunkingUtilTest {

    @Test
    @DisplayName("Splits 10MB file into correct number of 4MB chunks")
    void split_10mbFile_correctChunkCount() {
        byte[] data = new byte[10 * 1024 * 1024]; // 10 MB
        int chunkSize = 4 * 1024 * 1024;          // 4 MB
        List<ChunkData> chunks = ChunkingUtil.split(data, "test-job-1", chunkSize);
        // ceil(10/4) = 3 chunks
        assertThat(chunks).hasSize(3);
    }

    @Test
    @DisplayName("Last chunk is marked isLast=true")
    void split_lastChunk_isLastFlagSet() {
        byte[] data = new byte[5 * 1024 * 1024];
        List<ChunkData> chunks = ChunkingUtil.split(data, "job-abc", 4 * 1024 * 1024);
        assertThat(chunks.get(chunks.size() - 1).isLast()).isTrue();
        chunks.subList(0, chunks.size() - 1).forEach(c -> assertThat(c.isLast()).isFalse());
    }

    @Test
    @DisplayName("All chunks have valid SHA-256 checksums")
    void split_allChunks_haveValidChecksums() {
        byte[] data = new byte[8 * 1024 * 1024];
        new java.util.Random().nextBytes(data);
        List<ChunkData> chunks = ChunkingUtil.split(data, "job-xyz", 2 * 1024 * 1024);
        for (ChunkData chunk : chunks) {
            assertThatNoException().isThrownBy(() ->
                com.filetransfer.core.util.ChecksumUtil.verify(chunk.getData(), chunk.getChunkChecksum()));
        }
    }

    @Test
    @DisplayName("Chunk indices are sequential starting from 0")
    void split_chunkIndices_sequential() {
        byte[] data = new byte[12 * 1024 * 1024];
        List<ChunkData> chunks = ChunkingUtil.split(data, "job-seq", 4 * 1024 * 1024);
        for (int i = 0; i < chunks.size(); i++) {
            assertThat(chunks.get(i).getChunkIndex()).isEqualTo(i);
        }
    }

    @Test
    @DisplayName("Reassembled chunks equal original data")
    void split_reassemble_equalsOriginal() {
        byte[] original = new byte[7 * 1024 * 1024];
        new java.util.Random().nextBytes(original);
        List<ChunkData> chunks = ChunkingUtil.split(original, "job-reassemble", 3 * 1024 * 1024);

        java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
        chunks.stream()
              .sorted(java.util.Comparator.comparingInt(ChunkData::getChunkIndex))
              .forEach(c -> { try { baos.write(c.getData()); } catch (Exception ignored) {} });

        assertThat(baos.toByteArray()).isEqualTo(original);
    }

    @Test
    @DisplayName("Invalid chunk size throws IllegalArgumentException")
    void split_invalidChunkSize_throwsException() {
        byte[] data = new byte[1024];
        assertThatThrownBy(() -> ChunkingUtil.split(data, "job", 100))  // Too small
            .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @CsvSource({
        "1048576, 65536",          // 1MB → 64KB chunks
        "52428800, 4194304",       // 50MB → 4MB chunks
        "1073741824, 16777216"     // 1GB → 16MB chunks
    })
    @DisplayName("Adaptive chunk size returns correct size for file size")
    void adaptiveChunkSize_variousFileSizes(long fileSize, int expectedChunkSize) {
        assertThat(ChunkingUtil.adaptiveChunkSize(fileSize)).isEqualTo(expectedChunkSize);
    }
}
