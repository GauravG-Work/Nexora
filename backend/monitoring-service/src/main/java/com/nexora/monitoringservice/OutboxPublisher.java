package com.nexora.monitoringservice;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@EnableScheduling
@ConditionalOnProperty(name="nexora.kafka.enabled", havingValue="true")
public class OutboxPublisher {
    private final JdbcTemplate db;
    private final KafkaTemplate<String,String> kafka;
    public OutboxPublisher(JdbcTemplate db, KafkaTemplate<String,String> kafka) { this.db=db; this.kafka=kafka; }
    private record Entry(UUID id, String payload) {}
    @Scheduled(fixedDelayString="${nexora.kafka.outbox-delay-ms:1000}")
    @Transactional
    public void publish() {
        var entries=db.query("SELECT id,payload::text FROM nexora_monitoring.outbox WHERE published_at IS NULL "+
            "ORDER BY created_at LIMIT 10 FOR UPDATE SKIP LOCKED",
            (rs,n)->new Entry(rs.getObject(1,UUID.class),rs.getString(2)));
        for (var entry: entries) {
            try {
                kafka.send("nexora.incidents.detected.v1",entry.id().toString(),entry.payload()).get(5, TimeUnit.SECONDS);
                db.update("UPDATE nexora_monitoring.outbox SET published_at=now() WHERE id=?",entry.id());
            } catch (Exception ex) {
                throw new IllegalStateException("Outbox publish failed",ex);
            }
        }
    }
}

