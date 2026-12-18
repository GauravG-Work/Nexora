# Observability

The local configuration includes Prometheus scrape targets and alert rules, Loki log storage, Tempo tracing, an OpenTelemetry Collector and provisioned Grafana data sources and dashboard.

Set `NEXORA_OTLP_TRACES` to the collector's HTTP trace endpoint. Spring Boot exposes metrics at `/actuator/prometheus`. Set `LOGGING_FILE_NAME` to a JSON log file under the shared `/var/log/nexora` directory for file collection. The collector derives the log service name from the filename. Log files are read from the beginning after a collector restart, so duplicate ingestion is possible.

The local Loki and OTLP endpoints have no authentication. Restrict network access to the local environment. Production requires authenticated ingestion, network policies and retention configuration.

Verify with Docker running.

```powershell
python -m unittest discover -s tests/observability -v
```

The integration suite starts memory-limited disposable containers and checks OTLP traces, log collection, Prometheus scraping and Grafana provisioning.
