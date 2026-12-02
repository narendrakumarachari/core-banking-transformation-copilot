package com.abc.icbtc.broker;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.test.EmbeddedKafkaKraftBroker;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * A real Apache Kafka broker (KRaft mode, no ZooKeeper) for local runs without
 * Docker. It listens on {@code localhost:9092} and pre-creates the ICBTC
 * topics. Production would use a managed Kafka cluster (MSK, Confluent,
 * Event Hubs); the services only see the bootstrap address, so nothing else
 * changes.
 *
 * <p>Topics:
 * <ul>
 *   <li>{@code icbtc-events} - domain events from core-banking-service and
 *       data-quality-service (approval decided, copilot run completed, data
 *       quality profiled, reconciliation completed, ...);</li>
 *   <li>{@code icbtc-events-dlt} - dead-letter topic for events the
 *       notification service cannot process.</li>
 * </ul>
 */
@SpringBootApplication
@RestController
public class KafkaBrokerApplication {

    private static final Logger log = LoggerFactory.getLogger(KafkaBrokerApplication.class);

    public static void main(String[] args) {
        SpringApplication.run(KafkaBrokerApplication.class, args);
    }

    @Bean(destroyMethod = "destroy")
    public EmbeddedKafkaKraftBroker kafkaBroker(@Value("${icbtc.kafka.port:9092}") int port) {
        EmbeddedKafkaKraftBroker broker = new EmbeddedKafkaKraftBroker(1, 3, "icbtc-events", "icbtc-events-dlt");
        broker.kafkaPorts(port);
        broker.brokerProperties(Map.of(
                "auto.create.topics.enable", "true",
                "log.retention.hours", "168",
                "offsets.topic.replication.factor", "1",
                "transaction.state.log.replication.factor", "1"));
        broker.afterPropertiesSet();
        log.info("Kafka broker (KRaft) ready at {}", broker.getBrokersAsString());
        return broker;
    }

    @org.springframework.beans.factory.annotation.Autowired
    @org.springframework.context.annotation.Lazy
    private EmbeddedKafkaKraftBroker broker;

    @GetMapping("/broker")
    public Map<String, Object> info() {
        return Map.of("bootstrapServers", broker.getBrokersAsString(), "topics", broker.getTopics());
    }
}
