# Kafka event processing

Enable Kafka with `NEXORA_KAFKA_ENABLED=true` and set `NEXORA_KAFKA_BOOTSTRAP`. The default is disabled for isolated service tests. Local topics use one partition and one replica. Production deployments require reviewed broker authentication, replication and retention settings.

The monitoring service consumes `nexora.telemetry.v1`. A matching enabled rule writes an incident event to its transactional outbox. The publisher delivers it to `nexora.incidents.detected.v1`. The incident service deduplicates by event ID. Consumers retry failures twice with a one-second delay before publishing to the corresponding `.DLT` topic. Operators should investigate dead letters before replaying them.

The authenticated `POST /api/v1/telemetry` endpoint accepts version 1 events and returns 202 after Kafka acknowledges publication. Fields include `eventId`, `correlationId`, `serviceId`, `observedAt` and `errorRate` between 0 and 1. Detection rules contain a service ID and an error-rate threshold.

The outbox may publish a duplicate after an interrupted acknowledgement. The incident consumer handles duplicates through a unique creation key. The initial detector evaluates individual samples and does not yet implement sustained-window rules.

Build the backend and run the disposable integration test with Docker running.

```powershell
mvn -f backend/pom.xml package
python -m unittest discover -s tests/pipeline -v
```
