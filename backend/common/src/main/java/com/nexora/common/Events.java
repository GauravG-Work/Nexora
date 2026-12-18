package com.nexora.common;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class Events {
    private Events() {}
    public record Telemetry(int version, UUID eventId, UUID correlationId, UUID serviceId,
                            Instant observedAt, Double errorRate) {
        public Telemetry {
            if (version != 1 || eventId == null || correlationId == null || serviceId == null ||
                observedAt == null || errorRate == null || !Double.isFinite(errorRate) ||
                errorRate < 0 || errorRate > 1) throw new IllegalArgumentException("Invalid telemetry event");
        }
    }
    public record IncidentDetected(int version, UUID eventId, UUID correlationId, UUID serviceId,
                                   Instant observedAt, String title, String severity) {
        public IncidentDetected {
            if (version != 1 || eventId == null || correlationId == null || serviceId == null ||
                observedAt == null || title == null || title.isBlank() || title.length() > 300 ||
                severity == null || !severity.matches("SEV[1-4]"))
                throw new IllegalArgumentException("Invalid incident event");
        }
    }
}

