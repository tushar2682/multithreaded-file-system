-- Database initialization for file transfer system
CREATE TABLE IF NOT EXISTS transfer_jobs (
    job_id VARCHAR(36) PRIMARY KEY,
    original_filename VARCHAR(1000) NOT NULL,
    file_size_bytes BIGINT NOT NULL,
    total_chunks INT NOT NULL,
    chunks_received INT DEFAULT 0,
    chunk_size_bytes INT NOT NULL,
    file_checksum VARCHAR(64) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    sender_service_id VARCHAR(200) NOT NULL,
    receiver_service_id VARCHAR(200) NOT NULL,
    source_ip VARCHAR(45),
    destination_url VARCHAR(1000) NOT NULL,
    content_type VARCHAR(255),
    error_message VARCHAR(2000),
    retry_count INT DEFAULT 0,
    ai_classified_tag VARCHAR(100),
    anomaly_detected BOOLEAN DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW(),
    completed_at TIMESTAMP
);

CREATE TABLE IF NOT EXISTS transfer_chunks (
    id BIGSERIAL PRIMARY KEY,
    job_id VARCHAR(36) NOT NULL,
    chunk_index INT NOT NULL,
    chunk_size INT NOT NULL,
    chunk_checksum VARCHAR(64) NOT NULL,
    received BOOLEAN DEFAULT FALSE,
    verified BOOLEAN DEFAULT FALSE,
    retry_count INT DEFAULT 0,
    UNIQUE (job_id, chunk_index)
);

CREATE TABLE IF NOT EXISTS audit_log (
    id BIGSERIAL PRIMARY KEY,
    service_id VARCHAR(200),
    client_ip VARCHAR(45) NOT NULL,
    http_method VARCHAR(10) NOT NULL,
    request_uri VARCHAR(1000) NOT NULL,
    response_status INT NOT NULL,
    response_time_ms BIGINT,
    job_id VARCHAR(36),
    auth_type VARCHAR(20),
    denied_reason VARCHAR(500),
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS ai_jobs (
    ai_job_id VARCHAR(36) PRIMARY KEY,
    transfer_job_id VARCHAR(36) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'QUEUED',
    model VARCHAR(200),
    result_tag VARCHAR(200),
    error_message VARCHAR(2000),
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW(),
    completed_at TIMESTAMP
);

-- Indexes for performance
CREATE INDEX IF NOT EXISTS idx_transfer_jobs_status ON transfer_jobs(status);
CREATE INDEX IF NOT EXISTS idx_transfer_jobs_sender ON transfer_jobs(sender_service_id);
CREATE INDEX IF NOT EXISTS idx_transfer_jobs_created ON transfer_jobs(created_at);
CREATE INDEX IF NOT EXISTS idx_audit_log_service ON audit_log(service_id);
CREATE INDEX IF NOT EXISTS idx_audit_log_created ON audit_log(created_at);
CREATE INDEX IF NOT EXISTS idx_chunks_job_id ON transfer_chunks(job_id);
CREATE INDEX IF NOT EXISTS idx_ai_jobs_transfer_job_id ON ai_jobs(transfer_job_id);
