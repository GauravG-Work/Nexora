package com.nexora.incidentservice;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexora.common.Events;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name="nexora.kafka.enabled", havingValue="true")
public class IncidentConsumer {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    public IncidentConsumer(JdbcTemplate db,ObjectMapper json) { this.db=db; this.json=json; }
    @KafkaListener(topics="nexora.incidents.detected.v1",groupId="nexora-incidents-v1")
    @Transactional(rollbackFor=Exception.class)
    public void receive(String message) throws Exception {
        var event=json.readValue(message, Events.IncidentDetected.class);
        var ids=db.query("INSERT INTO nexora_incident.incidents(title,severity,primary_service_id,correlation_id,creation_key) "+
            "VALUES (?,?,?,?,?) ON CONFLICT (creation_key) DO NOTHING RETURNING id",
            (rs,n)->rs.getObject(1,UUID.class),event.title(),event.severity(),event.serviceId(),event.correlationId(),event.eventId());
        if (!ids.isEmpty()) {
            db.update("INSERT INTO nexora_incident.incident_events(incident_id,external_event_id,event_type) VALUES (?,?,'DETECTED')",
                ids.getFirst(),event.eventId());
        }
    }
}

