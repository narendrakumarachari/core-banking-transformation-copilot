package com.abc.icbtc.notification;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * ICBTC notification microservice (event-driven). It consumes domain events
 * from the Kafka topic {@code icbtc-events}, turns them into notifications for
 * the right users and roles, and serves them to the UI. Channels: in-app
 * (stored here) plus e-mail / SMS adapters (simulated outbox log unless an
 * SMTP host or SMS webhook is configured).
 */
@SpringBootApplication
public class NotificationServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(NotificationServiceApplication.class, args);
    }
}
