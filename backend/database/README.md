# Database migrations

Flyway applies the versioned SQL files in `migrations/` to PostgreSQL with pgvector. The schemas separate identity, incident, monitoring and remediation ownership. Cross-service references use UUIDs and are validated at the API boundary.

The initial vector dimension is 384. Changing embedding models may require a migration. All timestamps use `timestamptz`; use UTC in API responses. Telemetry payloads stay in their source systems. Define retention and database roles before deploying outside the local environment.

Run the disposable integration checks with Docker Desktop running.

```powershell
python -m unittest discover -s tests/database -v
```

The test starts a temporary PostgreSQL container, runs Flyway twice, checks constraints and removes the container. Docker pulls pinned images on first use.
