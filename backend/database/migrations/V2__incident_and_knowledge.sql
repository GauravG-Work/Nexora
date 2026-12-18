CREATE TABLE nexora_identity.users (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    subject text NOT NULL UNIQUE,
    display_name text NOT NULL,
    email text NOT NULL UNIQUE,
    role text NOT NULL CHECK (role IN ('VIEWER', 'OPERATOR', 'APPROVER', 'ADMIN')),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE nexora_incident.services (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name text NOT NULL,
    environment text NOT NULL,
    version text,
    UNIQUE (name, environment)
);

CREATE TABLE nexora_incident.incidents (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    title text NOT NULL CHECK (length(title) BETWEEN 1 AND 300),
    severity text NOT NULL CHECK (severity IN ('SEV1', 'SEV2', 'SEV3', 'SEV4')),
    status text NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'INVESTIGATING', 'RESOLVED')),
    primary_service_id uuid NOT NULL REFERENCES nexora_incident.services(id),
    owner_subject text,
    correlation_id uuid NOT NULL DEFAULT gen_random_uuid(),
    created_at timestamptz NOT NULL DEFAULT now(),
    resolved_at timestamptz,
    CHECK (resolved_at IS NULL OR resolved_at >= created_at),
    CHECK ((status = 'RESOLVED') = (resolved_at IS NOT NULL))
);
CREATE INDEX incidents_status_created_idx ON nexora_incident.incidents(status, created_at DESC);

CREATE TABLE nexora_incident.incident_events (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    incident_id uuid NOT NULL REFERENCES nexora_incident.incidents(id),
    external_event_id uuid UNIQUE,
    event_type text NOT NULL,
    payload jsonb NOT NULL DEFAULT '{}',
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX incident_events_incident_time_idx ON nexora_incident.incident_events(incident_id, created_at);

CREATE TABLE nexora_incident.investigations (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    incident_id uuid NOT NULL REFERENCES nexora_incident.incidents(id),
    status text NOT NULL CHECK (status IN ('PENDING', 'RUNNING', 'COMPLETE', 'FAILED')),
    report jsonb,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX investigations_incident_idx ON nexora_incident.investigations(incident_id, created_at DESC);

CREATE TABLE nexora_incident.evidence (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    investigation_id uuid NOT NULL REFERENCES nexora_incident.investigations(id),
    source_type text NOT NULL CHECK (source_type IN ('logs', 'metrics', 'traces', 'deployment', 'historical')),
    source_reference text NOT NULL,
    observed_at timestamptz NOT NULL,
    observation text NOT NULL,
    relevance text NOT NULL
);
CREATE INDEX evidence_investigation_idx ON nexora_incident.evidence(investigation_id);

CREATE TABLE nexora_incident.runbooks (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    title text NOT NULL,
    content text NOT NULL,
    embedding vector(384),
    created_at timestamptz NOT NULL DEFAULT now()
);
