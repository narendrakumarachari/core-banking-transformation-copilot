package com.abc.icbtc.notification;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consumes domain events from Kafka and routes them to recipients.
 *
 * <table>
 *   <tr><th>Event</th><th>Recipients</th></tr>
 *   <tr><td>COPILOT_RUN_COMPLETED</td><td>the requester; approver roles (architect, PM, compliance)</td></tr>
 *   <tr><td>APPROVAL_DECIDED</td><td>PM and administrator; final decisions also the analyst role</td></tr>
 *   <tr><td>AGENT_RUN_COMPLETED</td><td>the requester</td></tr>
 *   <tr><td>MAPPINGS_INFERRED</td><td>data engineers</td></tr>
 *   <tr><td>DQ_PROFILE_COMPLETED</td><td>data engineers (critical issues: also PM)</td></tr>
 *   <tr><td>RECONCILIATION_COMPLETED / DUAL_RUN_COMPLETED</td><td>data engineers, PM; differences: compliance</td></tr>
 * </table>
 * Processing is idempotent: an event already seen (same key) is skipped, so
 * redelivery after a rebalance does not duplicate notifications. Events that
 * fail are retried and then sent to the dead-letter topic (see KafkaConfig).
 */
@Service
public class NotificationRouter {

    /** Kafka header carrying a unique id per published event. */
    public static final String EVENT_ID_HEADER = "eventId";

    private static final Logger log = LoggerFactory.getLogger(NotificationRouter.class);

    private final NotificationRepository notifications;
    private final ChannelDispatcher dispatcher;
    private final ObjectMapper objectMapper;

    public NotificationRouter(NotificationRepository notifications, ChannelDispatcher dispatcher,
                              ObjectMapper objectMapper) {
        this.notifications = notifications;
        this.dispatcher = dispatcher;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = "${icbtc.kafka.topic:icbtc-events}", groupId = "notification-service")
    @Transactional
    public void onEvent(@Header(name = KafkaHeaders.RECEIVED_KEY, required = false) String eventType,
                        @Header(name = EVENT_ID_HEADER, required = false) byte[] eventId,
                        @Payload String payload) throws Exception {
        handle(eventType, payload, eventId == null ? null : new String(eventId, StandardCharsets.UTF_8));
    }

    @Transactional
    public List<Notification> handle(String eventType, String payload) throws Exception {
        return handle(eventType, payload, null);
    }

    /**
     * Idempotency key: the producer's unique {@code eventId} header when present (so two
     * identical-looking events are both delivered), otherwise a hash of type + payload.
     */
    @Transactional
    public List<Notification> handle(String eventType, String payload, String eventId) throws Exception {
        if (eventType == null || payload == null) {
            return List.of();
        }
        String key = eventId != null && !eventId.isBlank() ? hash("id|" + eventId) : hash(eventType + "|" + payload);
        if (notifications.existsByEventKey(key)) {
            log.debug("Duplicate event {} skipped", eventType);
            return List.of();
        }
        JsonNode e = objectMapper.readTree(payload);
        List<Notification> out = new ArrayList<>();
        switch (eventType) {
            case "COPILOT_RUN_COMPLETED" -> {
                String title = "Copilot finished: " + text(e, "title");
                String msg = "Requirement analysis " + text(e, "requirementAnalysisId") + " for "
                        + blankTo(text(e, "application"), "an unassigned application") + " and "
                        + text(e, "pendingTests") + " generated test(s) await approval ("
                        + text(e, "approvalsRequired") + " approver(s) required).";
                String link = "/copilot";
                out.add(new Notification(text(e, "requestedBy"), null, eventType, title, msg, link, "INFO", key));
                for (String role : List.of("SOLUTION_ARCHITECT", "PROJECT_MANAGER", "COMPLIANCE_OFFICER")) {
                    out.add(new Notification(null, role, eventType, "Approval needed: " + text(e, "title"), msg,
                            "/approvals", "ACTION", key));
                }
            }
            case "APPROVAL_DECIDED" -> {
                String status = text(e, "finalStatus");
                String msg = text(e, "decidedBy") + " " + text(e, "decision") + " " + text(e, "targetType") + " #"
                        + text(e, "targetId") + " - status now " + status + ".";
                String sev = "REJECTED".equals(status) ? "WARN" : "INFO";
                out.add(new Notification(null, "PROJECT_MANAGER", eventType, "Approval decision: " + status, msg,
                        "/approvals", sev, key));
                out.add(new Notification(null, "ADMINISTRATOR", eventType, "Approval decision: " + status, msg,
                        "/approvals", sev, key));
                if (!"PENDING".equals(status)) {
                    out.add(new Notification(null, "BUSINESS_ANALYST", eventType, "Item " + status.toLowerCase(),
                            msg, "/approvals", sev, key));
                }
            }
            case "AGENT_RUN_COMPLETED" -> out.add(new Notification(text(e, "requestedBy"), null, eventType,
                    "Agent run finished", "Orchestration " + text(e, "intent") + " completed: "
                    + text(e, "status") + ".", "/agents", "INFO", key));
            case "MAPPINGS_INFERRED" -> out.add(new Notification(null, "DATA_ENGINEER", eventType,
                    "New mappings to review", text(e, "count") + " mapping(s) inferred for " + text(e, "application")
                    + ".", "/migration", "ACTION", key));
            case "DQ_PROFILE_COMPLETED" -> {
                int critical = e.path("criticalIssues").asInt();
                String msg = text(e, "headline");
                out.add(new Notification(null, "DATA_ENGINEER", eventType, "Data-quality profile ready", msg,
                        "/data-quality", critical > 0 ? "WARN" : "INFO", key));
                if (critical > 0) {
                    out.add(new Notification(null, "PROJECT_MANAGER", eventType,
                            critical + " critical data-quality issue type(s)", msg, "/data-quality", "WARN", key));
                }
            }
            case "RECONCILIATION_COMPLETED", "DUAL_RUN_COMPLETED" -> {
                boolean balanced = e.path("balanced").asBoolean(false);
                String what = eventType.startsWith("DUAL") ? "Dual-run" : "Migration dry-run";
                String msg = text(e, "headline");
                String sev = balanced ? "INFO" : "WARN";
                out.add(new Notification(null, "DATA_ENGINEER", eventType, what + (balanced ? " balanced"
                        : " found differences"), msg, "/data-quality", sev, key));
                out.add(new Notification(null, "PROJECT_MANAGER", eventType, what + (balanced ? " balanced"
                        : " found differences"), msg, "/data-quality", sev, key));
                if (!balanced) {
                    out.add(new Notification(null, "COMPLIANCE_OFFICER", eventType, what + " differences need review",
                            msg, "/data-quality", "WARN", key));
                }
            }
            default -> {
                return List.of(); // KNOWLEDGE_ASKED and other events are not user-facing.
            }
        }
        List<Notification> saved = notifications.saveAll(out);
        saved.forEach(dispatcher::dispatch);
        log.info("Event {} -> {} notification(s)", eventType, saved.size());
        return saved;
    }

    private static String text(JsonNode e, String field) {
        JsonNode v = e.get(field);
        return v == null || v.isNull() ? "" : v.asText();
    }

    private static String blankTo(String s, String fallback) {
        return s == null || s.isBlank() ? fallback : s;
    }

    private static String hash(String s) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
    }
}
