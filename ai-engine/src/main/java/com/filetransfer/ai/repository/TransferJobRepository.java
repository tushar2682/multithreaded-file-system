package com.filetransfer.ai.repository;

import com.filetransfer.core.domain.TransferJob;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TransferJobRepository extends JpaRepository<TransferJob, String> {
    Optional<TransferJob> findByJobId(String jobId);
}

