# Security

Nexora is designed for a disposable local environment first. Production remediation remains disabled until a separate security review and operational controls are in place.

- Require JWT authentication and role-based authorization at protected endpoints.
- Use least-privilege credentials and Kubernetes service accounts.
- Treat logs, traces and retrieved documents as untrusted input.
- Restrict investigation tools to read-only allowlisted queries with timeouts.
- Require explicit human approval for the exact remediation action and target.
- Validate action parameters, prevent duplicate execution, and audit requests, approvals, execution and verification.
- Keep secrets out of evidence, logs and source control.

For security reports, contact the repository maintainers privately through the hosting platform. Avoid publishing exploit details in public issues.
