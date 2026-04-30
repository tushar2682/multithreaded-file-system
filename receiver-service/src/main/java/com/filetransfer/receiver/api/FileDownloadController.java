package com.filetransfer.receiver.api;

import com.filetransfer.core.dto.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.beans.factory.annotation.Value;

import java.nio.file.Files;
import java.nio.file.Path;

@RestController
@RequestMapping("/api/v1/receive")
@RequiredArgsConstructor
public class FileDownloadController {

    @Value("${receiver.storage-dir:/tmp/file-transfer/storage}")
    private String storageDir;

    @GetMapping(value = "/file/{jobId}", produces = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    @PreAuthorize("hasAnyRole('AI_SERVICE','RECEIVER','ADMIN')")
    public ResponseEntity<?> downloadAssembled(@PathVariable String jobId) {
        Path path = Path.of(storageDir).resolve(jobId + "_assembled");

        if (!Files.exists(path)) {
            return ResponseEntity.status(404)
                    .body(ApiResponse.error("Assembled file not found for job: " + jobId, "ASSEMBLED_FILE_NOT_FOUND"));
        }

        Resource resource = new FileSystemResource(path);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(resource);
    }
}

