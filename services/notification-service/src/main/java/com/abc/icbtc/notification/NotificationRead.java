package com.abc.icbtc.notification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

/** Per-user read receipt (role notifications are shared, so "read" is per user). */
@Entity
@Table(name = "notification_reads",
        uniqueConstraints = @UniqueConstraint(columnNames = {"notificationId", "username"}))
public class NotificationRead {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long notificationId;

    @Column(nullable = false, length = 160)
    private String username;

    @Column(nullable = false)
    private Instant readAt = Instant.now();

    protected NotificationRead() {
    }

    public NotificationRead(Long notificationId, String username) {
        this.notificationId = notificationId;
        this.username = username;
    }

    public Long getNotificationId() { return notificationId; }
}
