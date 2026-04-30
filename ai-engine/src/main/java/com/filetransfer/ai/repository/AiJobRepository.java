package com.filetransfer.ai.repository;

import com.filetransfer.core.domain.AiJob;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AiJobRepository extends JpaRepository<AiJob, String> {
    Optional<AiJob> findFirstByTransferJobIdOrderByCreatedAtDesc(String transferJobId);
}

