# Backend API

All paths are served through the gateway at `http://localhost:8080`. Each service also validates the bearer JWT. JWTs require the configured issuer and a `role` claim of VIEWER, OPERATOR, APPROVER or ADMIN. The signing secret must contain at least 32 bytes. Supply it through the environment.

Each service exposes its OpenAPI description at the authenticated `/v3/api-docs` endpoint on its own port. Gateway routing currently covers application endpoints only.

| Method | Path | Access |
| --- | --- | --- |
| GET | /api/v1/services | All roles |
| POST | /api/v1/services | Operator, admin |
| GET | /api/v1/incidents | All roles |
| POST | /api/v1/incidents | Operator, admin |
| GET | /api/v1/incidents/{id} | All roles |
| PATCH | /api/v1/incidents/{id}/status | Operator, admin |
| POST | /api/v1/incidents/{id}/investigate | Operator, admin |
| GET | /api/v1/incidents/{id}/investigation | All roles |
| GET | /api/v1/incidents/{id}/evidence | All roles |
| GET | /api/v1/incidents/{id}/recommendations | All roles |
| GET, POST | /api/v1/detection-rules | All roles for GET, operator or admin for POST |
| POST | /api/v1/telemetry | Operator or admin, Kafka enabled |

Incident listing accepts zero-based `page`, `size` from 1 to 100 and an optional status. Incident creation requires a UUID `Idempotency-Key` header. Reusing a key with different content returns 409. Investigation requests create or reuse a pending record. The investigation worker arrives in Phase 6.

Example incident body

```json
{"title":"Payment errors","severity":"SEV2","serviceId":"00000000-0000-0000-0000-000000000001"}
```

Register the service first and use its returned UUID. Status values are OPEN, INVESTIGATING and RESOLVED. Severity values range from SEV1 to SEV4. Validation errors return 400, missing records 404, conflicting data 409, and authorization failures 401 or 403.
