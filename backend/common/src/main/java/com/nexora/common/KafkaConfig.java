package com.nexora.common;

import org.apache.kafka.common.TopicPartition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.util.backoff.FixedBackOff;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
@ConditionalOnProperty(name="nexora.kafka.enabled", havingValue="true")
public class KafkaConfig {
    @Bean
    NewTopic telemetryTopic() { return TopicBuilder.name("nexora.telemetry.v1").partitions(1).replicas(1).build(); }
    @Bean
    NewTopic incidentTopic() { return TopicBuilder.name("nexora.incidents.detected.v1").partitions(1).replicas(1).build(); }
    @Bean
    NewTopic telemetryDeadLetters() { return TopicBuilder.name("nexora.telemetry.v1.DLT").partitions(1).replicas(1).build(); }
    @Bean
    NewTopic incidentDeadLetters() { return TopicBuilder.name("nexora.incidents.detected.v1.DLT").partitions(1).replicas(1).build(); }
    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String,String> template) {
        var recoverer = new DeadLetterPublishingRecoverer(template,
            (record, exception) -> new TopicPartition(record.topic()+".DLT", -1));
        recoverer.setFailIfSendResultIsError(true);
        return new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 2));
    }
}

