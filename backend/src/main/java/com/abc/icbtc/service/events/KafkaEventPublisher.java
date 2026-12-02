package com.abc.icbtc.service.events;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

/**
 * Real Kafka event publisher. Only created when
 * {@code icbtc.kafka.enabled=true} (env {@code ICBTC_KAFKA_ENABLED});
 * bootstrap servers come from {@code icbtc.kafka.bootstrap-servers}
 * (env {@code ICBTC_KAFKA_BOOTSTRAP_SERVERS}). A send failure is logged
 * and swallowed — publishing an event must never fail the request that
 * produced it.
 */
@Service
@ConditionalOnProperty(name = "icbtc.kafka.enabled", havingValue = "true")
public class KafkaEventPublisher implements EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaEventPublisher.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final String topic;

    public KafkaEventPublisher(KafkaTemplate<String, String> kafkaTemplate,
                               @Value("${icbtc.kafka.topic:icbtc-events}") String topic) {
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
    }

    @Override
    public void publish(String eventType, String payloadJson) {
        try {
            // Unique eventId header: consumers de-duplicate on it (redelivery-safe) without
            // dropping a new event whose payload matches an earlier one.
            org.apache.kafka.clients.producer.ProducerRecord<String, String> record =
                    new org.apache.kafka.clients.producer.ProducerRecord<>(topic, eventType, payloadJson);
            record.headers().add("eventId", java.util.UUID.randomUUID().toString()
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            kafkaTemplate.send(record);
            log.info("[kafka events] published {} to topic {}", eventType, topic);
        } catch (Exception ex) {
            log.error("[kafka events] failed to publish {} to topic {}: {}",
                    eventType, topic, ex.getMessage());
        }
    }

    @Override
    public String source() {
        return "kafka";
    }
}
