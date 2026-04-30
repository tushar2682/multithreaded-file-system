# Documentation Overview

This folder contains the raw data and specifications for the Enterprise File Transfer System.

## Architecture
The system architecture is defined using Mermaid. You can find the source in [architecture.mermaid](./architecture.mermaid).

### Visual Preview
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

## API Specification
The raw API data (endpoints, methods, parameters) is available in [api_raw_data.json](./api_raw_data.json).

## Database Schema
The SQL initialization script for PostgreSQL can be found in [../db/init.sql](../db/init.sql).

---
*Note: Due to environment restrictions, generated PNG images are stored in the system's temporary artifacts folder. Please use the Mermaid source above to render the diagrams in your preferred viewer.*
