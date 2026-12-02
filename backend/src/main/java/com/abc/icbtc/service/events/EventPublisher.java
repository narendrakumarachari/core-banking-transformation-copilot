package com.abc.icbtc.service.events;

/**
 * Publishes domain events. The payload is a JSON string
 * built by the caller; the publisher only transports it. Two
 * implementations exist: {@link InMemoryEventPublisher} (the default,
 * clearly labelled mock — used whenever Kafka is not enabled) and
 * {@link KafkaEventPublisher} (real Kafka, behind
 * {@code icbtc.kafka.enabled=true}).
 */
public interface EventPublisher {

    /** Event types published by the platform. */
    String AGENT_RUN_COMPLETED = "AGENT_RUN_COMPLETED";
    String APPROVAL_DECIDED = "APPROVAL_DECIDED";
    String KNOWLEDGE_ASKED = "KNOWLEDGE_ASKED";
    String COPILOT_RUN_COMPLETED = "COPILOT_RUN_COMPLETED";
    String MAPPINGS_INFERRED = "MAPPINGS_INFERRED";

    /**
     * Publishes one event. Implementations must never throw for a
     * publishing failure in a way that breaks the caller's request —
     * the in-memory publisher cannot fail, and the Kafka publisher logs
     * and swallows send failures.
     */
    void publish(String eventType, String payloadJson);

    /** Where events go: "mock" for the in-memory publisher, "kafka" for Kafka. */
    String source();
}
