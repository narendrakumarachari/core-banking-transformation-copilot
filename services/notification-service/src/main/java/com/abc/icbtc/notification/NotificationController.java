package com.abc.icbtc.notification;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Notifications for the signed-in user (addressed to them or to their role). */
@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationRepository notifications;
    private final NotificationReadRepository reads;
    private final DeliveryLogRepository deliveries;

    public NotificationController(NotificationRepository notifications, NotificationReadRepository reads,
                                  DeliveryLogRepository deliveries) {
        this.notifications = notifications;
        this.reads = reads;
        this.deliveries = deliveries;
    }

    public record NotificationView(Long id, String eventType, String title, String message, String link,
                                   String severity, String createdAt, boolean read, String audience) {
    }

    @GetMapping
    @Transactional(readOnly = true)
    public Map<String, Object> mine(Authentication auth) {
        List<Notification> list = notifications.forUser(auth.getName(), role(auth)).stream().limit(50).toList();
        Set<Long> readIds = reads.findByUsernameAndNotificationIdIn(auth.getName(),
                list.stream().map(Notification::getId).toList()).stream()
                .map(NotificationRead::getNotificationId).collect(Collectors.toSet());
        List<NotificationView> views = list.stream().map(n -> new NotificationView(n.getId(), n.getEventType(),
                n.getTitle(), n.getMessage(), n.getLink(), n.getSeverity(), n.getCreatedAt().toString(),
                readIds.contains(n.getId()), n.getRecipientUser() != null ? "you" : "role " + n.getRecipientRole()))
                .toList();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("unread", views.stream().filter(v -> !v.read()).count());
        out.put("items", views);
        return out;
    }

    @PostMapping("/{id}/read")
    @Transactional
    public ResponseEntity<Void> markRead(@PathVariable Long id, Authentication auth) {
        Notification n = notifications.findById(id).orElseThrow(() -> new NoSuchElementException("Not found"));
        boolean mine = auth.getName().equals(n.getRecipientUser()) || role(auth).equals(n.getRecipientRole());
        if (!mine) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        if (!reads.existsByNotificationIdAndUsername(id, auth.getName())) {
            reads.save(new NotificationRead(id, auth.getName()));
        }
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/read-all")
    @Transactional
    public ResponseEntity<Void> markAllRead(Authentication auth) {
        for (Notification n : notifications.forUser(auth.getName(), role(auth))) {
            if (!reads.existsByNotificationIdAndUsername(n.getId(), auth.getName())) {
                reads.save(new NotificationRead(n.getId(), auth.getName()));
            }
        }
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/admin/stats")
    public Map<String, Object> stats() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("totalNotifications", notifications.count());
        out.put("inAppDelivered", deliveries.countByChannelAndStatus("IN_APP", "DELIVERED"));
        out.put("webhookSent", deliveries.countByChannelAndStatus("WEBHOOK", "SENT"));
        out.put("webhookSimulated", deliveries.countByChannelAndStatus("WEBHOOK", "SIMULATED"));
        out.put("webhookFailed", deliveries.countByChannelAndStatus("WEBHOOK", "FAILED"));
        return out;
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, String>> notFound(NoSuchElementException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", ex.getMessage()));
    }

    private static String role(Authentication auth) {
        return auth.getAuthorities().stream().map(a -> a.getAuthority().replaceFirst("^ROLE_", ""))
                .findFirst().orElse("");
    }
}
