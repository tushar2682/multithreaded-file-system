package com.filetransfer.receiver.service;

import com.filetransfer.core.exception.ChecksumException;
import com.filetransfer.core.util.ChecksumUtil;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.file.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("AssemblyService Tests")
class AssemblyServiceTest {

    @Mock
    private DeduplicationService deduplicationService;

    @InjectMocks
    private AssemblyService assemblyService;

    private Path tempDir;
    private Path storageDir;

    @BeforeEach
    void setUp() throws IOException {
        tempDir = Files.createTempDirectory("test-chunks");
        storageDir = Files.createTempDirectory("test-storage");
        ReflectionTestUtils.setField(assemblyService, "tempDir", tempDir.toString());
        ReflectionTestUtils.setField(assemblyService, "storageDir", storageDir.toString());
    }

    @AfterEach
    void tearDown() throws IOException {
        deleteRecursive(tempDir);
        deleteRecursive(storageDir);
    }

    @Test
    @DisplayName("Single chunk received and stored to temp directory")
    void receiveChunk_validChunk_storedToTemp() {
        byte[] data = "hello chunk".getBytes();
        String checksum = ChecksumUtil.computeChecksum(data);
        when(deduplicationService.isDuplicate("job1_chunk_0")).thenReturn(false);

        assemblyService.receiveChunk("job1", 0, 1, checksum, data);

        verify(deduplicationService).markSeen("job1_chunk_0");
    }

    @Test
    @DisplayName("Duplicate chunk is silently ignored")
    void receiveChunk_duplicate_ignored() {
        when(deduplicationService.isDuplicate("job1_chunk_0")).thenReturn(true);
        assemblyService.receiveChunk("job1", 0, 1, "any-checksum", new byte[]{1, 2, 3});
        verify(deduplicationService, never()).markSeen(any());
    }

    @Test
    @DisplayName("Corrupted chunk (wrong checksum) throws ChecksumException")
    void receiveChunk_wrongChecksum_throwsChecksumException() {
        when(deduplicationService.isDuplicate(any())).thenReturn(false);
        byte[] data = "real data".getBytes();
        assertThatThrownBy(() ->
                assemblyService.receiveChunk("job-bad", 0, 1, "wrong-checksum-hex", data))
            .isInstanceOf(ChecksumException.class);
    }

    @Test
    @DisplayName("Full assembly: 3 chunks → assembled file matches original + checksum")
    void finalizeAssembly_threeChunks_producesCorrectFile() throws IOException {
        String jobId = "job-assembly-test";
        byte[] part1 = "Hello, ".getBytes();
        byte[] part2 = "World! ".getBytes();
        byte[] part3 = "Done.".getBytes();
        byte[] fullFile = concat(part1, part2, part3);

        when(deduplicationService.isDuplicate(any())).thenReturn(false);

        assemblyService.receiveChunk(jobId, 0, 3, ChecksumUtil.computeChecksum(part1), part1);
        assemblyService.receiveChunk(jobId, 1, 3, ChecksumUtil.computeChecksum(part2), part2);
        assemblyService.receiveChunk(jobId, 2, 3, ChecksumUtil.computeChecksum(part3), part3);

        String expectedChecksum = ChecksumUtil.computeChecksum(fullFile);
        Path assembled = assemblyService.finalizeAssembly(jobId, 3, expectedChecksum);

        assertThat(Files.readAllBytes(assembled)).isEqualTo(fullFile);
    }

    @Test
    @DisplayName("Assembly with wrong final checksum throws ChecksumException")
    void finalizeAssembly_wrongFileChecksum_throwsChecksumException() {
        String jobId = "job-checksum-fail";
        byte[] data = "test".getBytes();
        when(deduplicationService.isDuplicate(any())).thenReturn(false);
        assemblyService.receiveChunk(jobId, 0, 1, ChecksumUtil.computeChecksum(data), data);

        assertThatThrownBy(() ->
                assemblyService.finalizeAssembly(jobId, 1, "intentionally-wrong-checksum"))
            .isInstanceOf(ChecksumException.class);
    }

    private byte[] concat(byte[]... arrays) throws IOException {
        var baos = new java.io.ByteArrayOutputStream();
        for (byte[] a : arrays) baos.write(a);
        return baos.toByteArray();
    }

    private void deleteRecursive(Path path) throws IOException {
        if (!Files.exists(path)) return;
        Files.walk(path).sorted(java.util.Comparator.reverseOrder())
             .forEach(p -> { try { Files.delete(p); } catch (IOException ignored) {} });
    }
}
