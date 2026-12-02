package com.abc.icbtc.notification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Outbound channel delivery record (e-mail / SMS adapters), kept for audit. */
@Entity
@Table(name = "notification_deliveries")
public class DeliveryLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long notificationId;

    @Column(nullable = false, length = 10)
    private String channel;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(length = 300)
    private String detail;

    @Column(nullable = false)
    private Instant at = Instant.now();

    protected DeliveryLog() {
    }

    public DeliveryLog(Long notificationId, String channel, String status, String detail) {
        this.notificationId = notificationId;
        this.channel = channel;
        this.status = status;
        this.detail = detail;
    }

    public String getChannel() { return channel; }
    public String getStatus() { return status; }
}
