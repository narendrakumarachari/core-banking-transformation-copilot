package com.abc.icbtc.notification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

/** One notification, addressed to a user and/or a role. */
@Entity
@Table(name = "notifications", indexes = {
        @Index(name = "idx_notif_user", columnList = "recipientUser"),
        @Index(name = "idx_notif_role", columnList = "recipientRole")})
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 160)
    private String recipientUser;

    @Column(length = 40)
    private String recipientRole;

    @Column(nullable = false, length = 60)
    private String eventType;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, length = 1000)
    private String message;

    @Column(length = 200)
    private String link;

    @Column(nullable = false, length = 10)
    private String severity;

    @Column(nullable = false, length = 64)
    private String eventKey;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected Notification() {
    }

    public Notification(String recipientUser, String recipientRole, String eventType, String title, String message,
                        String link, String severity, String eventKey) {
        this.recipientUser = recipientUser;
        this.recipientRole = recipientRole;
        this.eventType = eventType;
        this.title = title.length() > 200 ? title.substring(0, 200) : title;
        this.message = message.length() > 1000 ? message.substring(0, 1000) : message;
        this.link = link;
        this.severity = severity;
        this.eventKey = eventKey;
    }

    public Long getId() { return id; }
    public String getRecipientUser() { return recipientUser; }
    public String getRecipientRole() { return recipientRole; }
    public String getEventType() { return eventType; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public String getLink() { return link; }
    public String getSeverity() { return severity; }
    public String getEventKey() { return eventKey; }
    public Instant getCreatedAt() { return createdAt; }
}
