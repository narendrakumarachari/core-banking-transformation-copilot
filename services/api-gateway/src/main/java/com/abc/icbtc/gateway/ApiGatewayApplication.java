package com.abc.icbtc.gateway;

import static org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions.uri;
import static org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions.route;
import static org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions.http;
import static org.springframework.cloud.gateway.server.mvc.predicate.GatewayRequestPredicates.path;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerRequest;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * ICBTC API gateway: the single entry point (port 8080) in front of the
 * microservices. The frontend and the phone link only ever talk to this.
 * <ul>
 *   <li>{@code /api/v1/notifications/**} -> notification-service (8083)</li>
 *   <li>{@code /api/v1/data-quality/**} -> data-quality-service (8084)</li>
 *   <li>everything else under {@code /api}, Swagger and actuator -> core-banking-service (8081)</li>
 * </ul>
 * Every request gets an {@code X-Request-Id} (kept if the caller sent a valid
 * one) that each service logs as {@code traceId}. Authentication is enforced
 * by each service from the same JWT, so the gateway stays a thin router
 * (and can later add rate limiting or mTLS without touching services).
 * {@code GET /gateway/health} aggregates the health of every service.
 */
@SpringBootApplication
@RestController
public class ApiGatewayApplication {

    private final Map<String, String> services = new LinkedHashMap<>();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();

    public ApiGatewayApplication(@Value("${icbtc.services.core:http://localhost:8081}") String core,
                                 @Value("${icbtc.services.notification:http://localhost:8083}") String notification,
                                 @Value("${icbtc.services.data-quality:http://localhost:8084}") String dataQuality,
                                 @Value("${icbtc.services.kafka-broker:http://localhost:8090}") String broker) {
        services.put("core-banking-service", core);
        services.put("notification-service", notification);
        services.put("data-quality-service", dataQuality);
        services.put("kafka-broker", broker);
    }

    public static void main(String[] args) {
        SpringApplication.run(ApiGatewayApplication.class, args);
    }

    /** Adds or keeps a valid X-Request-Id for cross-service tracing. */
    static Function<ServerRequest, ServerRequest> requestId() {
        return request -> {
            String id = request.headers().firstHeader("X-Request-Id");
            if (id == null || id.isBlank() || id.length() > 64 || !id.matches("[A-Za-z0-9._-]+")) {
                id = UUID.randomUUID().toString();
            }
            String safeId = id;
            // set (not add): an unsafe incoming value must be replaced, not kept as the first value.
            return ServerRequest.from(request).headers(h -> h.set("X-Request-Id", safeId)).build();
        };
    }

    @Bean
    @org.springframework.core.annotation.Order(1)
    public RouterFunction<ServerResponse> notificationRoutes() {
        return route("notification-service")
                .route(path("/api/v1/notifications", "/api/v1/notifications/**"), http())
                .before(uri(services.get("notification-service")))
                .before(requestId())
                .build();
    }

    @Bean
    @org.springframework.core.annotation.Order(2)
    public RouterFunction<ServerResponse> dataQualityRoutes() {
        return route("data-quality-service")
                .route(path("/api/v1/data-quality/**"), http())
                .before(uri(services.get("data-quality-service")))
                .before(requestId())
                .build();
    }

    @Bean
    @org.springframework.core.annotation.Order(100)
    public RouterFunction<ServerResponse> coreRoutes() {
        return route("core-banking-service")
                .route(path("/api/**", "/v3/api-docs/**", "/swagger-ui/**", "/actuator/**"), http())
                .before(uri(services.get("core-banking-service")))
                .before(requestId())
                .build();
    }

    @GetMapping("/gateway/health")
    public Map<String, Object> health() {
        Map<String, Object> out = new LinkedHashMap<>();
        boolean allUp = true;
        for (Map.Entry<String, String> s : services.entrySet()) {
            String status;
            try {
                HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(s.getValue() + "/actuator/health"))
                        .timeout(Duration.ofSeconds(3)).GET().build(), HttpResponse.BodyHandlers.ofString());
                status = r.statusCode() == 200 && r.body().contains("\"UP\"") ? "UP" : "DOWN";
            } catch (Exception ex) {
                status = "DOWN";
            }
            allUp &= "UP".equals(status);
            out.put(s.getKey(), Map.of("url", s.getValue(), "status", status));
        }
        return Map.of("status", allUp ? "UP" : "DEGRADED", "gateway", "UP", "services", out);
    }
}
