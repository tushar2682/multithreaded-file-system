package com.filetransfer.core.domain;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

/**
 * Immutable audit record written for every API access.
 * Never updated — security audit trail.
 */
@Entity
@Table(name = "audit_log")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "service_id")
    private String serviceId;   // JWT subject (server identity)

    @Column(name = "client_ip", nullable = false)
    private String clientIp;

    @Column(name = "http_method", nullable = false, length = 10)
    private String httpMethod;

    @Column(name = "request_uri", nullable = false, length = 1000)
    private String requestUri;

    @Column(name = "response_status", nullable = false)
    private Integer responseStatus;

    @Column(name = "response_time_ms")
    private Long responseTimeMs;

    @Column(name = "job_id")
    private String jobId;

    @Column(name = "auth_type", length = 20)
    private String authType;   // JWT | API_KEY | MTLS | ANONYMOUS

    @Column(name = "denied_reason", length = 500)
    private String deniedReason;   // Populated when access is blocked

    @CreationTimestamp
    @Column(name = "created_at", updatable = false, nullable = false)
    private Instant createdAt;
}
