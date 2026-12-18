# Technical decisions

## 2026-12-18 — Service boundaries

Use independently deployable gateway, incident, monitoring, AI and remediation services. Detection and event processing initially belong to monitoring. Knowledge retrieval initially belongs to the incident service. See [the service boundary decision](docs/decisions/001-service-boundaries.md).

## 2026-12-18 — Database and resource limits

Use versioned Flyway SQL migrations with separate PostgreSQL schemas and pgvector dimension 384. Cross-service references are validated through APIs. Local containers use hard memory limits and a combined budget, as described in [the resource budget](docs/resource-budget.md).

## 2026-12-18 — Backend security

Validate signed JWTs at the gateway and each service, requiring an issuer, subject, expiry and an allowlisted role. Local signing secrets are supplied through environment variables. The gateway forwards only selected request headers.

## 2026-12-18 — Event delivery

Use a PostgreSQL outbox for detected incidents and idempotent consumers. Delivery is at least once. Bound retries and route failed messages to dead-letter topics.

## 2026-12-18 — Local telemetry

Use Micrometer and OpenTelemetry for Spring instrumentation. Collect structured files and OTLP telemetry with the collector. Keep local telemetry endpoints on an isolated network.
