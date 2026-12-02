package com.abc.icbtc.notification;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Outbound channels. In-app delivery is the stored notification itself. For
 * ACTION and WARN notifications an e-mail / chat message is also sent:
 * <ul>
 *   <li>if {@code ICBTC_NOTIFY_WEBHOOK_URL} is set (e.g. a Teams or Slack
 *       incoming webhook), the message is POSTed there;</li>
 *   <li>otherwise it is written to the delivery log as SIMULATED, so the demo
 *       shows the channel without sending anything outside the laptop.</li>
 * </ul>
 * Message bodies never contain account numbers (notification standard).
 */
@Component
public class ChannelDispatcher {

    private static final Logger log = LoggerFactory.getLogger(ChannelDispatcher.class);

    private final DeliveryLogRepository deliveries;
    private final String webhookUrl;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    public ChannelDispatcher(DeliveryLogRepository deliveries,
                             @Value("${icbtc.notify.webhook-url:}") String webhookUrl) {
        this.deliveries = deliveries;
        this.webhookUrl = webhookUrl == null ? "" : webhookUrl.trim();
    }

    public void dispatch(Notification n) {
        deliveries.save(new DeliveryLog(n.getId(), "IN_APP", "DELIVERED", null));
        if (!"ACTION".equals(n.getSeverity()) && !"WARN".equals(n.getSeverity())) {
            return;
        }
        String target = n.getRecipientUser() != null ? n.getRecipientUser() : "role " + n.getRecipientRole();
        if (webhookUrl.isEmpty()) {
            deliveries.save(new DeliveryLog(n.getId(), "WEBHOOK", "SIMULATED", "Would notify " + target + ": "
                    + n.getTitle()));
            return;
        }
        try {
            String body = "{\"text\": \"" + (n.getTitle() + " - " + n.getMessage()).replace("\\", "\\\\")
                    .replace("\"", "'") + "\"}";
            HttpResponse<Void> r = http.send(HttpRequest.newBuilder(URI.create(webhookUrl))
                            .timeout(Duration.ofSeconds(5)).header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                    HttpResponse.BodyHandlers.discarding());
            deliveries.save(new DeliveryLog(n.getId(), "WEBHOOK", r.statusCode() < 300 ? "SENT" : "FAILED",
                    "HTTP " + r.statusCode()));
        } catch (Exception ex) {
            log.warn("Webhook delivery failed ({})", ex.getClass().getSimpleName());
            deliveries.save(new DeliveryLog(n.getId(), "WEBHOOK", "FAILED", ex.getClass().getSimpleName()));
        }
    }
}
