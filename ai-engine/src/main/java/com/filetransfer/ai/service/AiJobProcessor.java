package com.filetransfer.ai.service;

import com.filetransfer.ai.repository.TransferJobRepository;
import com.filetransfer.ai.security.ServiceTokenProvider;
import com.filetransfer.core.domain.TransferJob;
import com.filetransfer.core.util.ChecksumUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;

@Service
@Slf4j
@RequiredArgsConstructor
public class AiJobProcessor {

    private final TransferJobRepository transferJobRepository;
    private final AnomalyDetectionService anomalyDetectionService;
    private final RestTemplate restTemplate;
    private final ServiceTokenProvider serviceTokenProvider;

    @Value("${ai.receiver-base-url}")
    private String receiverBaseUrl;

    @Value("${ai.receiver-auth-token:}")
    private String receiverAuthToken;

    /**
     * Minimal “AI” processing stub:
     * - downloads assembled file bytes from receiver
     * - computes checksum and assigns a simple tag based on file magic/heuristics
     * - updates TransferJob fields (aiClassifiedTag / anomalyDetected)
     */
    public String process(String transferJobId) {
        TransferJob job = transferJobRepository.findByJobId(transferJobId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown transfer job: " + transferJobId));

        byte[] bytes = downloadAssembledFile(transferJobId);

        // Verify we didn't fetch garbage; receiver already verified at finalize, but this is cheap.
        String checksum = ChecksumUtil.computeChecksum(bytes);
        if (job.getFileChecksum() != null && !job.getFileChecksum().equalsIgnoreCase(checksum)) {
            throw new IllegalStateException("Assembled file checksum mismatch for job=" + transferJobId);
        }

        String tag = classify(bytes, job.getContentType(), job.getOriginalFilename());
        job.setAiClassifiedTag(tag);

        // Anomaly is based on transfer stats; we don't have duration in DB here reliably,
        // so just keep current value unless caller updates it elsewhere.
        if (Boolean.TRUE.equals(job.getAnomalyDetected())) {
            // already flagged by sender/receiver; keep true
        } else {
            // If we ever add transfer duration, we can call anomalyDetectionService.evaluateTransfer(...)
            job.setAnomalyDetected(false);
        }

        transferJobRepository.save(job);
        return tag;
    }

    private byte[] downloadAssembledFile(String transferJobId) {
        HttpHeaders headers = new HttpHeaders();
        String token = receiverAuthToken;
        if (token == null || token.isBlank()) {
            token = serviceTokenProvider.getOrFetchToken();
        }
        if (token != null && !token.isBlank()) {
            headers.set("Authorization", "Bearer " + token);
        }

        ResponseEntity<byte[]> resp = restTemplate.exchange(
                receiverBaseUrl + "/api/v1/receive/file/" + transferJobId,
                HttpMethod.GET,
                new org.springframework.http.HttpEntity<>(headers),
                byte[].class
        );

        if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null) {
            throw new IllegalStateException("Receiver returned " + resp.getStatusCode() + " for job=" + transferJobId);
        }
        return resp.getBody();
    }

    private String classify(byte[] bytes, String contentType, String filename) {
        String ct = contentType == null ? "" : contentType.toLowerCase();
        String fn = filename == null ? "" : filename.toLowerCase();

        if (ct.contains("pdf") || fn.endsWith(".pdf")) return "DOCUMENT_PDF";
        if (ct.contains("json") || fn.endsWith(".json")) return "DATA_JSON";
        if (ct.contains("text") || fn.endsWith(".txt") || fn.endsWith(".md")) return "TEXT";
        if (ct.contains("image") || fn.endsWith(".png") || fn.endsWith(".jpg") || fn.endsWith(".jpeg")) return "IMAGE";

        // quick heuristic: mostly printable ASCII?
        int sample = Math.min(bytes.length, 4096);
        int printable = 0;
        for (int i = 0; i < sample; i++) {
            byte b = bytes[i];
            if (b == 9 || b == 10 || b == 13 || (b >= 32 && b <= 126)) printable++;
        }
        double ratio = sample == 0 ? 0 : (printable * 1.0 / sample);
        if (ratio > 0.9) {
            String snippet = new String(bytes, 0, Math.min(bytes.length, 200), StandardCharsets.UTF_8);
            if (snippet.contains("{") && snippet.contains("}")) return "TEXT_LIKE";
        }
        return "BINARY_OR_UNKNOWN";
    }
}

