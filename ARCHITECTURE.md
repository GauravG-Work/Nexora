# Nexora architecture

## Scope

Nexora monitors a local test application, detects incidents, collects evidence, and proposes controlled recovery actions. The initial release uses simulated remediation. Production execution is disabled pending separate security review and operational controls.

## Service boundaries

| Component | Owns |
| --- | --- |
| API gateway | External routing, JWT validation, request limits and correlation IDs |
| Incident service | Incident lifecycle, investigation records, evidence references and history |
| Monitoring service | Telemetry ingestion, detection rules, Kafka processing and incident triggers |
| AI service | Read-only telemetry queries, LangGraph investigation and structured recommendations |
| Remediation service | Allowlist, approvals, simulated execution, verification and audit records |
| Knowledge retrieval | Runbook and historical incident retrieval through the incident service initially |
| Notifications | Incident notifications through an event consumer when implemented |
| Frontend | Operator views and explicit approval interactions |

Backend services use Java 21 and Spring Boot. The AI service uses Python 3.12, FastAPI and LangGraph. The frontend uses React and TypeScript. Separate services own their records; initially they may share a PostgreSQL instance with separate schemas and credentials. pgvector supports retrieval and Redis is reserved for short-lived coordination or caching.

## Data flow

```mermaid
flowchart LR
    App[Test services] --> OTel[OpenTelemetry]
    OTel --> Telemetry[Prometheus / Loki / Tempo]
    Telemetry --> Monitor[Monitoring service]
    Monitor --> Kafka[Kafka]
    Kafka --> Incidents[Incident service]
    Incidents --> AI[AI service]
    AI --> Telemetry
    AI --> Incidents
    UI[React UI] --> Gateway[API gateway]
    Gateway --> Incidents
    Gateway --> Remediation[Remediation service]
    Remediation --> Audit[PostgreSQL audit records]
    Incidents --> DB[PostgreSQL / pgvector]
    Grafana --> Telemetry
```

REST handles synchronous requests. Kafka carries asynchronous events with correlation IDs and stable event IDs. Consumers will use bounded retries, dead-letter topics and idempotent processing. Service-to-service requests must authenticate and enforce authorization at the receiving service.

## Evidence and investigation

The investigation planner invokes log, metric, trace and deployment analysis with read-only, bounded tools. Findings retain source type, source reference, observed time, observation and relevance. Root-cause analysis separates observations, inferences, hypotheses and missing evidence. Recommendations reference allowlisted actions and include verification criteria. Missing telemetry produces an explicit gap.

## Trust boundaries

Treat telemetry and retrieved documents as untrusted data. The AI receives no shell or cluster administrator access. The remediation service validates targets and parameters independently, requires a human approval bound to the exact action, and records all state transitions. See [SECURITY.md](SECURITY.md).

## Delivery

Docker Compose will provide a disposable local environment. Kubernetes manifests will use least-privilege service accounts and health probes. Terraform will describe infrastructure where needed. GitHub Actions will run tests and safety gates. These deployment artifacts are scheduled for later phases.

## Evaluation

Each agent will be evaluated independently against labelled cases, with separate development, validation and sealed test splits. Deterministic schema, citation and safety checks gate changes. Human review covers sampled reports. See [the evaluation plan](docs/agent-evaluation.md).
