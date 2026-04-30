# 🚀 Enterprise AI-Augmented Multithreaded File Transfer System

[![Java Version](https://img.shields.io/badge/Java-21-orange)](https://openjdk.org/projects/jdk/21/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.2-brightgreen)](https://spring.io/projects/spring-boot)
[![Docker](https://img.shields.io/badge/Docker-Enabled-blue)](https://www.docker.com/)
[![Kubernetes](https://img.shields.io/badge/K8s-Ready-blue)](https://kubernetes.io/)

A production-grade, high-performance server-to-server file transfer system featuring parallel chunking, AI-driven anomaly detection, and robust security governance.

---

## 🏗️ System Architecture

The system utilizes a distributed microservices architecture optimized for high-throughput file transfers and real-time observability.

```mermaid
graph TD
    subgraph "External Clients / CLI"
        CLI["💻 File Transfer UI / API Client"]
    end

    subgraph "Sender Cluster (:8080)"
        S_API["🔌 Intake API"]
        S_CH["📦 Chunking Engine"]
        S_SEC["🔐 Security (JWT/API-Key)"]
        S_UL["🚀 Parallel Uploader (N Threads)"]
    end

    subgraph "Receiver Cluster (:8081)"
        R_API["🔌 Receipt API"]
        R_AS["🏗️ Assembly Engine"]
        R_CK["✅ Checksum Verifier"]
        R_DED["♻️ Redis Deduplicator"]
    end

    subgraph "AI Governance (:8082)"
        AI_AN["🧠 Anomaly Detector"]
        AI_SCH["📅 Scheduling Advisor"]
    end

    subgraph "Shared Infrastructure"
        Redis[("🚀 Redis (Pub/Sub & Dedup)")]
        DB[("🗄️ PostgreSQL (Jobs & Audit)")]
        Prom[("📊 Prometheus & Grafana")]
    end

    CLI <--> S_API
    S_API --- S_SEC
    S_API --- S_CH
    S_CH --- S_UL
    S_UL -- "Encrypted Chunks" --> R_API
    R_API --- R_DED
    R_API --- R_AS
    R_AS --- R_CK
    R_CK --> DB
    R_API <--> Redis
    S_API <--> Redis
    Redis <--> AI_AN
    AI_AN <--> AI_SCH
    S_API -- "Metrics" --> Prom
    R_API -- "Metrics" --> Prom
```

### Core Components
- **Sender Service:** Handles file intake, partitions files into encrypted chunks, and manages parallel uploads with configurable thread pools.
- **Receiver Service:** Manages chunk receipt, ensures data integrity via SHA-256 checksums, and handles out-of-order chunk assembly.
- **AI Engine:** Monitors transfer rates in real-time to detect anomalies and provides scheduling advice based on network congestion.
- **Security Library:** Shared module providing stateless JWT authentication and API-Key validation for server-to-server trust.

---

## 🛠️ Technical Stack

| Category | Technology |
| :--- | :--- |
| **Backend** | Java 21, Spring Boot 3.2, Spring Security, Spring Data JPA |
| **Concurrency** | ExecutorService (Thread Pools), Virtual Threads |
| **Security** | JWT (JJWT), BCrypt, Bucket4j (Rate Limiting) |
| **Resilience** | Resilience4j (Retry, Circuit Breaker) |
| **Persistence** | PostgreSQL 16, Redis 7 (Pub/Sub & Caching) |
| **Observability** | Prometheus, Grafana, Zipkin (Tracing) |
| **DevOps** | Docker, Docker Compose, Kubernetes, Maven |

---

## 🚀 Local Deployment Guide (Docker)

The entire system is containerized for seamless local execution.

### 1. Prerequisites
- [Docker Desktop](https://www.docker.com/products/docker-desktop/) installed.
- 4GB+ RAM allocated to Docker.

### 2. Launching the System
Execute the following command in the root directory:
```bash
docker-compose up --build -d
```

### 3. Service Endpoints
| Service | Port | Description |
| :--- | :--- | :--- |
| **Sender API** | `8080` | Entry point for initiating transfers |
| **Receiver API** | `8081` | Internal endpoint for chunk receipt |
| **AI Engine** | `8082` | Governance and Monitoring |
| **Grafana** | `3000` | Dashboards (admin/admin) |
| **Prometheus** | `9090` | Time-series metrics |
| **Zipkin** | `9411` | Distributed tracing UI |

---

## 📡 API Reference & Verification

### Authentication
To obtain a server-to-server JWT:
```bash
curl -X POST http://localhost:8080/api/v1/auth/token \
  -H "Content-Type: application/json" \
  -d '{"clientId":"sender-service","secret":"sender-secret-change-me"}'
```

### Initiating a Transfer
```bash
curl -X POST http://localhost:8080/api/v1/transfer/initiate \
  -H "Authorization: Bearer <TOKEN>" \
  -F "file=@/path/to/your/file"
```

### API Documentation (Swagger)
Once the system is running, access the interactive API docs:
- **Sender:** `http://localhost:8080/swagger-ui.html`
- **Receiver:** `http://localhost:8081/swagger-ui.html`

---

## 📸 Monitoring & Insights

The system provides deep insights into transfer performance and anomaly detection via the integrated observability stack.

- **Real-time Throughput:** Monitor bits/sec per job.
- **Error Rates:** Track chunk retries and checksum failures.
- **AI Alerts:** Get notified via Redis Pub/Sub when transfer patterns deviate from the baseline.

---

Developed for high-scale enterprise file orchestration.
