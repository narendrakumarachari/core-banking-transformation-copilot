package com.abc.icbtc.service.events;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * MOCK event publisher (default). Keeps the last 100 events in an
 * in-memory ring buffer and logs every publish. This is the publisher in
 * use whenever Kafka is not enabled — every response and log line that
 * mentions events says so. Nothing here leaves the process.
 */
@Service
@ConditionalOnProperty(name = "icbtc.kafka.enabled", havingValue = "false", matchIfMissing = true)
public class InMemoryEventPublisher implements EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(InMemoryEventPublisher.class);

    /** Ring-buffer capacity: only the most recent events are retained. */
    public static final int CAPACITY = 100;

    /** One published event, as recorded by the mock publisher. */
    public record PublishedEvent(String eventType, String payloadJson, Instant publishedAt,
                                 String source) {
    }

    private final Deque<PublishedEvent> events = new ArrayDeque<>();

    @Override
    public synchronized void publish(String eventType, String payloadJson) {
        PublishedEvent event = new PublishedEvent(eventType, payloadJson, Instant.now(), "mock");
        events.addLast(event);
        while (events.size() > CAPACITY) {
            events.removeFirst();
        }
        log.info("[mock events] published {} payload={}", eventType, payloadJson);
    }

    @Override
    public String source() {
        return "mock";
    }

    /** The retained events, oldest first. Test and diagnostic use. */
    public synchronized List<PublishedEvent> recentEvents() {
        return List.copyOf(events);
    }
}
