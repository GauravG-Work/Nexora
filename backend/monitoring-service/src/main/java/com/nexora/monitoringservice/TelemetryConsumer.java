package com.nexora.monitoringservice;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexora.common.Events;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name="nexora.kafka.enabled", havingValue="true")
public class TelemetryConsumer {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    public TelemetryConsumer(JdbcTemplate db, ObjectMapper json) { this.db=db; this.json=json; }

    @KafkaListener(topics="${nexora.kafka.telemetry-topic:nexora.telemetry.v1}",
                   groupId="nexora-monitoring-v1")
    @Transactional(rollbackFor=Exception.class)
    public void receive(String message) throws Exception {
        Events.Telemetry event=json.readValue(message, Events.Telemetry.class);
        int inserted=db.update("INSERT INTO nexora_monitoring.processed_events(event_id) VALUES (?) ON CONFLICT DO NOTHING", event.eventId());
        if (inserted == 0) return;
        Boolean triggered=db.queryForObject("SELECT EXISTS (SELECT 1 FROM nexora_monitoring.detection_rules "+
            "WHERE enabled AND configuration->>'serviceId'=? AND (configuration->>'errorRateThreshold')::double precision <= ?)",
            Boolean.class,event.serviceId().toString(),event.errorRate());
        if (!Boolean.TRUE.equals(triggered)) return;
        var detected=new Events.IncidentDetected(1,event.eventId(),event.correlationId(),event.serviceId(),
            event.observedAt(),"Elevated HTTP error rate","SEV2");
        db.update("INSERT INTO nexora_monitoring.outbox(id,correlation_id,event_type,payload) VALUES (?,?,'INCIDENT_DETECTED',?::jsonb)",
            event.eventId(),event.correlationId(),json.writeValueAsString(detected));
    }
}

