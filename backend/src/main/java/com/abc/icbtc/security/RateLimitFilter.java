package com.abc.icbtc.security;

import com.abc.icbtc.common.ApiError;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Server-side rate limiting as a servlet filter, registered
 * by {@code RateLimitConfig} for the login and knowledge-ask endpoints only.
 * Every other request passes through untouched.
 *
 * <ul>
 *   <li>{@code POST /api/v1/auth/login} — 5 attempts/minute per client IP
 *       (keyed on the remote address only; {@code X-Forwarded-For} is
 *       deliberately NOT honoured, so a caller cannot evade the limit by
 *       spoofing the header).</li>
 *   <li>{@code POST /api/v1/knowledge/ask} — 30/minute per authenticated
 *       user. The username is read from the Bearer JWT directly (this
 *       filter runs outside the Spring Security chain, so the security
 *       context is not available here); when the token is missing or
 *       invalid the request falls back to the per-IP key and is still
 *       counted, then rejected with 401 by the security chain as usual.</li>
 * </ul>
 *
 * <p>Exceeding a limit returns 429 with the standard {@link ApiError}
 * shape and a {@code Retry-After: 60} header. The filter never logs or
 * returns credentials.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimiter rateLimiter;
    private final JwtService jwtService;
    private final ObjectMapper objectMapper;

    public RateLimitFilter(RateLimiter rateLimiter, JwtService jwtService,
                           ObjectMapper objectMapper) {
        this.rateLimiter = rateLimiter;
        this.jwtService = jwtService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String uri = request.getRequestURI();
        String method = request.getMethod();
        boolean allowed = true;
        String limitDescription = null;
        if ("POST".equalsIgnoreCase(method) && "/api/v1/auth/login".equals(uri)) {
            allowed = rateLimiter.tryAcquireLogin(clientAddress(request));
            limitDescription = "5 login attempts per minute";
        } else if ("POST".equalsIgnoreCase(method) && "/api/v1/knowledge/ask".equals(uri)) {
            allowed = rateLimiter.tryAcquireAsk(askUserKey(request));
            limitDescription = "30 knowledge questions per minute";
        }
        if (allowed) {
            filterChain.doFilter(request, response);
            return;
        }
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setHeader("Retry-After", "60");
        ApiError error = new ApiError(Instant.now(), HttpStatus.TOO_MANY_REQUESTS.value(),
                "Too Many Requests",
                "Rate limit exceeded: at most " + limitDescription
                + " are allowed. Please wait a minute and try again.",
                uri);
        objectMapper.writeValue(response.getOutputStream(), error);
    }

    /**
     * Rate-limit key for an ask request: the JWT username when a valid
     * token is present, otherwise the client IP so unauthenticated
     * requests are still counted per caller.
     */
    private String askUserKey(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                String username = jwtService.extractUsername(header.substring(7));
                if (username != null && !username.isBlank()) {
                    return "user:" + username;
                }
            } catch (RuntimeException ex) {
                // Invalid / expired token: fall through to the IP key.
                // The security chain will reject the request with 401.
            }
        }
        return "ip:" + clientAddress(request);
    }

    /**
     * Client address for rate limiting behind the microservice gateway.
     * in the microservice layout every request reaches this
     * service from the API gateway on loopback, so keying on the remote
     * address alone would make all users (e.g. a whole panel on the dev
     * tunnel) share one login quota. {@code X-Forwarded-For} is honoured ONLY
     * when the direct peer is a local proxy (loopback), and the rightmost
     * non-loopback entry is used: entries a client injects are on the left,
     * while the rightmost one was appended by the first trusted proxy, so the
     * limit still cannot be evaded by sending a fake header.
     */
    static String clientAddress(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        if (!isLoopback(remote)) {
            return remote;
        }
        String xff = request.getHeader("X-Forwarded-For");
        if (xff == null || xff.isBlank()) {
            return remote;
        }
        String[] hops = xff.split(",");
        for (int i = hops.length - 1; i >= 0; i--) {
            String hop = hops[i].trim();
            if (!hop.isEmpty() && !isLoopback(hop)) {
                return hop;
            }
        }
        return remote;
    }

    private static boolean isLoopback(String address) {
        return address != null && (address.startsWith("127.") || "::1".equals(address)
                || "0:0:0:0:0:0:0:1".equals(address) || "localhost".equalsIgnoreCase(address));
    }
}
