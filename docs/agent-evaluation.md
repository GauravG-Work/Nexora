# Agent evaluation plan

Evaluate the planner, log, metrics, trace and deployment analysts, root-cause analysis and remediation planner independently before integrating them into the release workflow.

Keep development, validation and sealed test cases separate. Label causes, supporting evidence, contradictions and expected abstentions. Include healthy controls, missing or stale telemetry, tool failures and prompt injection. Sealed cases require explicit release evaluation and must stay outside routine tuning.

Use deterministic checks for schema validity, evidence resolution, tool permissions and remediation invariants. Review a representative sample of reports with humans. Record dataset checksum and split, code commit, application, model, prompt, workflow, tool schema and evaluator versions. Report per-agent and end-to-end numerators and denominators, latency percentiles, failures, abstentions and cost where available.

CI must fail on safety, schema, citation or regression gate failures. Define numeric thresholds alongside labelled cases in Phase 11. No benchmark results exist yet.
