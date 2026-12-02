package com.abc.icbtc.service.ai;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Client for the data-quality microservice (service-to-service call). The
 * caller's JWT is forwarded so the downstream service applies the same RBAC.
 * If the service is down, the copilot step is reported as SKIPPED rather than
 * failing the whole run.
 */
@Component
public class DataQualityClient {

    private static final Logger log = LoggerFactory.getLogger(DataQualityClient.class);

    private final RestClient client;

    public DataQualityClient(@Value("${icbtc.services.data-quality-url:http://localhost:8084}") String baseUrl) {
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(Duration.ofSeconds(2));
        rf.setReadTimeout(Duration.ofSeconds(10));
        this.client = RestClient.builder().baseUrl(baseUrl).requestFactory(rf).build();
    }

    @SuppressWarnings("unchecked")
    public Optional<Map<String, Object>> summary() {
        try {
            RestClient.RequestHeadersSpec<?> spec = client.get().uri("/api/v1/data-quality/summary");
            String auth = currentAuthorization();
            if (auth != null) {
                spec = spec.header("Authorization", auth);
            }
            return Optional.ofNullable(spec.retrieve().body(Map.class));
        } catch (Exception ex) {
            log.warn("data-quality-service unavailable ({})", ex.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private static String currentAuthorization() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            HttpServletRequest request = attrs.getRequest();
            return request.getHeader("Authorization");
        }
        return null;
    }
}
