# Technical decisions

## 2026-12-18 — Service boundaries

Use independently deployable gateway, incident, monitoring, AI and remediation services. Detection and event processing initially belong to monitoring. Knowledge retrieval initially belongs to the incident service. See [the service boundary decision](docs/decisions/001-service-boundaries.md).

## 2026-12-18 — Database and resource limits

Use versioned Flyway SQL migrations with separate PostgreSQL schemas and pgvector dimension 384. Cross-service references are validated through APIs. Local containers use hard memory limits and a combined budget, as described in [the resource budget](docs/resource-budget.md).
