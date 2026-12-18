# Technical decisions

## 2026-12-18 — Service boundaries

Use independently deployable gateway, incident, monitoring, AI and remediation services. Detection and event processing initially belong to monitoring. Knowledge retrieval initially belongs to the incident service. See [the service boundary decision](docs/decisions/001-service-boundaries.md).
