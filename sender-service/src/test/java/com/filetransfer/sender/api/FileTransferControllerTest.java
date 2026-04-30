package com.filetransfer.sender.api;

import com.filetransfer.core.domain.TransferJob;
import com.filetransfer.core.domain.TransferStatus;
import com.filetransfer.sender.service.TransferOrchestrator;
import com.filetransfer.sender.repository.TransferJobRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(FileTransferController.class)
@DisplayName("FileTransferController Tests")
class FileTransferControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private TransferOrchestrator orchestrator;

    @MockBean
    private TransferJobRepository jobRepository;

    @Test
    @WithMockUser(username = "sender-service", roles = "SENDER")
    @DisplayName("POST /initiate with valid file returns 202 ACCEPTED")
    void initiateTransfer_validFile_returns202() throws Exception {
        TransferJob mockJob = TransferJob.builder()
                .jobId("job-123")
                .originalFilename("test.bin")
                .fileSizeBytes(1024L)
                .totalChunks(1)
                .status(TransferStatus.PENDING)
                .build();

        when(orchestrator.initiateTransfer(any(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(mockJob);

        MockMultipartFile file = new MockMultipartFile(
                "file", "test.bin", MediaType.APPLICATION_OCTET_STREAM_VALUE,
                new byte[1024]);

        mockMvc.perform(multipart("/api/v1/transfer/initiate")
                        .file(file)
                        .with(csrf()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.jobId").value("job-123"))
                .andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    @Test
    @DisplayName("POST /initiate without authentication returns 401")
    void initiateTransfer_noAuth_returns401() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "test.bin", MediaType.APPLICATION_OCTET_STREAM_VALUE, new byte[100]);

        mockMvc.perform(multipart("/api/v1/transfer/initiate").file(file))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "RECEIVER") // Wrong role
    @DisplayName("POST /initiate with RECEIVER role returns 403")
    void initiateTransfer_wrongRole_returns403() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "test.bin", MediaType.APPLICATION_OCTET_STREAM_VALUE, new byte[100]);

        mockMvc.perform(multipart("/api/v1/transfer/initiate")
                        .file(file)
                        .with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "sender-service", roles = "SENDER")
    @DisplayName("GET /{jobId} for known job returns 200 with job details")
    void getJobStatus_knownJob_returns200() throws Exception {
        TransferJob job = TransferJob.builder()
                .jobId("job-456")
                .originalFilename("file.zip")
                .fileSizeBytes(5000L)
                .totalChunks(2)
                .chunksReceived(1)
                .status(TransferStatus.IN_PROGRESS)
                .build();

        when(jobRepository.findByJobId("job-456")).thenReturn(Optional.of(job));

        mockMvc.perform(get("/api/v1/transfer/job-456"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.data.chunksReceived").value(1));
    }

    @Test
    @WithMockUser(username = "sender-service", roles = "SENDER")
    @DisplayName("GET /{jobId} for unknown job returns 404")
    void getJobStatus_unknownJob_returns404() throws Exception {
        when(jobRepository.findByJobId("unknown")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/v1/transfer/unknown"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("JOB_NOT_FOUND"));
    }
}
