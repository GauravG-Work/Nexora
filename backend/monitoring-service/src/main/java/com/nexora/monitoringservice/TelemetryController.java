package com.nexora.monitoringservice;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexora.common.Events;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@ConditionalOnProperty(name="nexora.kafka.enabled", havingValue="true")
public class TelemetryController {
    private final KafkaTemplate<String,String> kafka;
    private final ObjectMapper json;
    public TelemetryController(KafkaTemplate<String,String> kafka, ObjectMapper json) {
        this.kafka=kafka; this.json=json;
    }
    @PostMapping("/api/v1/telemetry")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("hasAnyRole('OPERATOR','ADMIN')")
    public void ingest(@RequestBody Events.Telemetry event) {
        try {
            kafka.send("nexora.telemetry.v1",event.serviceId().toString(),json.writeValueAsString(event))
                .get(7, TimeUnit.SECONDS);
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Telemetry publication failed");
        }
    }
}
