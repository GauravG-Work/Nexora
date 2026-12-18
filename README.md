# Nexora

Nexora is an incident response platform for monitoring distributed services, investigating failures with evidence, and recommending human-approved remediation.

## Current status

Phase 1 establishes the architecture and repository layout. Application services, migrations, deployment files, and benchmarks are planned and are not yet runnable. See [the architecture](ARCHITECTURE.md) and [the roadmap](docs/roadmap.md).

See [project progress](PROJECT_PROGRESS.md) for verified phase results and [decisions](DECISIONS.md) for technical choices.

## Development environment

The Windows workspace has Java 21, Python 3.12, Node.js 24, Maven 3.9.11, Docker Compose, kubectl, and Terraform available. In PowerShell, select the project toolchain from the repository root.

```powershell
. .\scripts\dev-env.ps1
java -version
python --version
node --version
mvn --version
docker compose version
```

The environment script uses the locally installed Microsoft JDK 21, Python launcher, NVM Node 24, and Maven in `.tools`. These paths describe the current Windows setup. Other environments can use equivalent tools on PATH.

## Verify Phase 1

```powershell
python -m unittest discover -s tests/architecture -v
```

This checks the repository structure and documentation links. There is no application server to start in Phase 1.

Phase 2 provides PostgreSQL migrations. With Docker running, verify them with `python -m unittest discover -s tests/database -v`. See [the resource budget](docs/resource-budget.md) before starting services.

Phase 3 provides the Spring Boot backend. Package it with `mvn -f backend/pom.xml package` and run `python -m unittest discover -s tests/backend -v` with Docker running. See [backend API documentation](docs/api/backend.md) for configuration and endpoints.

Phase 4 adds the [Kafka event pipeline](docs/kafka.md). Verify it with `python -m unittest discover -s tests/pipeline -v` after packaging the backend.

Phase 5 adds [observability configuration](docs/observability.md). Verify it with `python -m unittest discover -s tests/observability -v` while Docker is running.

## Repository

| Path | Purpose |
| --- | --- |
| `backend/` | Java and Spring Boot service boundaries |
| `ai-service/` | Python investigation workflow and evaluation |
| `frontend/` | React and TypeScript interface |
| `infrastructure/` | Local containers, Kubernetes, and Terraform |
| `monitoring/` | Telemetry collection and dashboards |
| `docs/` | Decisions, contracts, and milestones |
| `tests/` | Repository checks and future integration tests |

Read [CONTRIBUTING.md](CONTRIBUTING.md) and [SECURITY.md](SECURITY.md) before contributing.
