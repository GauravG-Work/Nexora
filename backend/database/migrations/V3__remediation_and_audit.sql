-- Incident IDs cross a service boundary and are validated through the incident API.
CREATE TABLE nexora_remediation.actions (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    incident_id uuid NOT NULL,
    action_type text NOT NULL,
    target_service text NOT NULL,
    namespace text NOT NULL,
    parameters jsonb NOT NULL,
    risk_level text NOT NULL CHECK (risk_level IN ('LOW', 'MEDIUM', 'HIGH')),
    idempotency_key uuid NOT NULL UNIQUE,
    status text NOT NULL DEFAULT 'PROPOSED' CHECK (status IN
        ('PROPOSED', 'APPROVED', 'REJECTED', 'EXECUTING', 'SUCCEEDED', 'FAILED', 'VERIFIED')),
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX actions_incident_idx ON nexora_remediation.actions(incident_id, created_at DESC);

CREATE TABLE nexora_remediation.approvals (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    action_id uuid NOT NULL UNIQUE REFERENCES nexora_remediation.actions(id),
    approved_by text NOT NULL,
    decision text NOT NULL CHECK (decision IN ('APPROVED', 'REJECTED')),
    action_digest text NOT NULL,
    expires_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    CHECK (expires_at > created_at)
);

CREATE TABLE nexora_remediation.audit_logs (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    action_id uuid NOT NULL REFERENCES nexora_remediation.actions(id),
    actor text NOT NULL,
    operation text NOT NULL,
    details jsonb NOT NULL DEFAULT '{}',
    previous_hash text,
    record_hash text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX audit_action_time_idx ON nexora_remediation.audit_logs(action_id, created_at);
