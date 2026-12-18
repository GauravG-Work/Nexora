# 001: Service boundaries

## Decision

Use independently deployable gateway, incident, monitoring, AI and remediation services. Keep detection and event processing inside monitoring initially. Keep knowledge retrieval with incident history until its workload warrants a separate service.

## Rationale

This separates privileged remediation from read-only investigation while limiting the number of services to operate locally. Services communicate through REST and Kafka. Each service owns its database schema and publishes versioned contracts.

## Consequences

Service boundaries require explicit authentication, timeouts, idempotency and observability. Additional deployment units can be introduced when operational evidence warrants them.
