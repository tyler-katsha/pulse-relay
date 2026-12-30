# PulseRelay

[![PulseRelay CI](https://github.com/tyler-katsha/pulse-relay/actions/workflows/ci.yml/badge.svg)](https://github.com/tyler-katsha/pulse-relay/actions/workflows/ci.yml)

PulseRelay is a multi-tenant, event-driven webhook delivery and observability platform built as a polyglot monorepo. It combines a **Java/Spring Boot** control plane, a concurrent **Go** delivery engine and WebSocket gateway, a **Python/FastAPI** anomaly detector, and a **React/TypeScript** dashboard backed by **PostgreSQL**, **Redis**, and **RabbitMQ**.

---

## System Architecture

```mermaid
flowchart LR
    Client["React + TypeScript Dashboard<br/>(web)"]
    Java["Java / Spring Boot Orchestrator<br/>(orchestrator)"]
    Go["Go Delivery Engine & WS Hub<br/>(delivery-engine)"]
    Py["Python / FastAPI Anomaly Detector<br/>(anomaly-detector)"]
    Target["Customer Webhook Endpoint"]

    PG[("PostgreSQL<br/>Users, Endpoints,<br/>Event Logs, Incidents")]
    Redis[("Redis<br/>Refresh Token Families,<br/>Bucket4j Rate Limits")]
    RMQ(("RabbitMQ<br/>pulserelay.exchange"))

    Client -- "REST API (JWT)" --> Java
    Client <-- "Live Telemetry & Alerts<br/>(WebSockets)" --> Go

    Java <--> PG
    Java <--> Redis
    Java -- "Publish: event.ingested" --> RMQ
    RMQ -- "Consume: telemetry, DLQ,<br/>incident.alert" --> Java

    RMQ -- "Consume: event.ingested<br/>& incidents.alerts.ws.queue" --> Go
    Go -- "Signed HTTP POST<br/>(HMAC-SHA256)" --> Target
    Go -- "Publish: telemetry.delivery,<br/>events.retry.queue, DLQ" --> RMQ
    Go <--> Redis

    RMQ -- "Consume: telemetry.delivery.queue" --> Py
    Py -- "Publish: incident.alert" --> RMQ
```

---

## Services Overview

| Folder | Stack | Responsibility |
| :--- | :--- | :--- |
| `orchestrator/` | Java 21, Spring Boot, JPA, Flyway, Bucket4j | Multi-tenant auth, JWT & refresh-token rotation, endpoint CRUD, rate limiting, DLQ replay API, and incident persistence. |
| `delivery-engine/` | Go, goroutine worker pool, `amqp091-go`, WebSockets | Concurrent webhook delivery with HMAC-SHA256 signing, 4xx/5xx retry & DLQ routing, telemetry emission, and tenant-scoped WebSocket broadcasts. |
| `anomaly-detector/` | Python 3.12, FastAPI, `pika` | Consumes delivery telemetry from RabbitMQ, detects latency and error-rate spikes, publishes `incident.alert` events, and exposes `/health` and `/metrics/{endpoint_id}`. |
| `web/` | React 19, TypeScript, Vite, Tailwind CSS v4, Nginx | Dashboard for managing endpoints, inspecting live event streams and latency charts, resolving incidents, and replaying Dead Letter Queue events. |

---

## Key Engineering Decisions

* **HMAC-SHA256 Webhook Signing:** Every outbound webhook payload dispatched by the Go worker pool is cryptographically signed using the endpoint's secret so downstream consumers can verify payload authenticity and integrity.
* **Atomic Redis Lua Refresh-Token Rotation & Reuse Detection:** Refresh tokens are stored in Redis by session family (`auth:refresh:{userId}:{familyId}`). A single atomic Lua script (`rotate-refresh-token.lua`) validates, rotates, and detects token reuse in one round-trip—immediately revoking the entire session family if a previously rotated token is replayed.
* **Distributed Rate Limiting:** API rate limiting in the Spring Boot orchestrator uses Bucket4j backed by Redis (`ProxyManager`) rather than in-memory state, keeping limits consistent across horizontal replicas.
* **RabbitMQ Retry, DLQ, and Fan-Out Topology:**
    * `5xx` and timeout failures route to `events.retry.queue` with a dead-letter routing key back to `event.ingested` for controlled backoff without retry loops.
    * `4xx` responses or exhausted retries route directly to the Dead Letter Queue for inspection and one-click or bulk replay from the UI.
    * Incident alerts (`incident.alert`) fan out to separate queues—one for Java persistence and a dedicated `incidents.alerts.ws.queue` for Go WebSocket broadcasting—preventing competing-consumer message loss.
* **Cross-Service Integration Testing & Parallel CI:**
    * **Java:** 102 unit/slice tests plus `@SpringBootTest` integration suites (`AuthenticationFlowIT`, `TokenSessionServiceIT`) running against real PostgreSQL, RabbitMQ, and Redis containers via **Testcontainers**.
    * **Go:** Race-enabled unit tests and `//go:build integration` tests verifying real RabbitMQ delivery, retry/DLQ routing, WebSocket alert broadcasting, and Redis round-trips.
    * **Python:** `pytest` integration tests verifying real RabbitMQ telemetry consumption, spike alerting, malformed-payload resilience, and FastAPI endpoints.
    * **CI:** Root `.github/workflows/ci.yml` runs all four service pipelines (including frontend ESLint + `tsc` + Vite build) in parallel on every push and pull request.

---

## Quick Start

### Prerequisites
* Docker & Docker Compose
* Java 21, Go 1.22+, Python 3.12+, and Node.js 22+ (for local service runs)

### 1. Configure Environment Variables
Create a root `.env` file for shared broker credentials:

```env
DOCKER_TAG=3.13-management-alpine
BROKER_USER=guest
BROKER_PASS=guest
```

Then configure each service's `.env` using its respective `.env.example` (e.g., `web/.env.example`, `orchestrator/.env`).

### 2. Start Shared Infrastructure
```bash
docker compose up -d
```

RabbitMQ Management UI will be available at `http://localhost:15672`.

### 3. Run the Services Locally

**Java Orchestrator:**
```bash
cd orchestrator
./mvnw spring-boot:run
```

**Go Delivery Engine:**
```bash
cd delivery-engine
go run ./cmd/api
```

**Python Anomaly Detector:**
```bash
cd anomaly-detector
pip install -r requirements.txt
uvicorn app.main:app --reload
```

**React Frontend:**
```bash
cd web
npm ci
npm run dev
```

---

## Running Tests

| Service | Command |
| :--- | :--- |
| **Java (Unit + Testcontainers IT)** | `cd orchestrator && ./mvnw -B verify` |
| **Go (Unit + Integration)** | `cd delivery-engine && go test -v -race ./... && go test -v -race -tags=integration ./...` |
| **Python (Integration)** | `cd anomaly-detector && pytest -v -m integration` |
| **React (Lint + Type-check + Build)** | `cd web && npm run lint && npm run build` |