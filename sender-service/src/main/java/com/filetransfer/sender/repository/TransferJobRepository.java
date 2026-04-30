package com.filetransfer.sender.repository;

import com.filetransfer.core.domain.TransferJob;
import com.filetransfer.core.domain.TransferStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TransferJobRepository extends JpaRepository<TransferJob, String> {

    Optional<TransferJob> findByJobId(String jobId);

    List<TransferJob> findByStatus(TransferStatus status);

    List<TransferJob> findBySenderServiceId(String senderServiceId);

    @Modifying
    @Query("UPDATE TransferJob j SET j.status = :status WHERE j.jobId = :jobId")
    int updateStatus(String jobId, TransferStatus status);

    @Modifying
    @Query("UPDATE TransferJob j SET j.chunksReceived = j.chunksReceived + 1 WHERE j.jobId = :jobId")
    int incrementChunksReceived(String jobId);

    boolean existsByJobId(String jobId);
}
