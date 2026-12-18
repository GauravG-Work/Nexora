package com.nexora.common;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EventsTest {
    @Test void rejectsInvalidTelemetry() {
        UUID id=UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () -> new Events.Telemetry(1,id,id,id,Instant.now(),Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> new Events.Telemetry(1,id,id,id,Instant.now(),1.1));
        assertThrows(IllegalArgumentException.class, () -> new Events.Telemetry(2,id,id,id,Instant.now(),0.1));
        assertDoesNotThrow(() -> new Events.Telemetry(1,id,id,id,Instant.now(),0.1));
    }
    @Test void rejectsInvalidIncident() {
        UUID id=UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () -> new Events.IncidentDetected(1,id,id,id,Instant.now(),"","SEV2"));
    }
}
