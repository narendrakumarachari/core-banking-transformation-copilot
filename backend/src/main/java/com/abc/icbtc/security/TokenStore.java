package com.abc.icbtc.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Session hardening:
 * <ul>
 *   <li><b>Refresh tokens</b>: opaque random values, stored only as SHA-256
 *       hashes, delivered in an HttpOnly + SameSite=Strict cookie (never
 *       readable by JavaScript), rotated on every use, revoked on logout.</li>
 *   <li><b>Access-token revocation</b>: logout adds the JWT id ({@code jti})
 *       to a deny-list until its natural expiry.</li>
 * </ul>
 * The access token itself lives only in browser memory (not localStorage).
 * State is in-memory: a restart logs users out, which is acceptable for this
 * prototype; production would use Redis or the database (see security docs).
 */
@Component
public class TokenStore {

    public record RefreshSession(String username, Instant expiresAt) {
    }

    private final SecureRandom random = new SecureRandom();
    private final Map<String, RefreshSession> refreshByHash = new ConcurrentHashMap<>();
    private final Map<String, Instant> revokedJti = new ConcurrentHashMap<>();
    private final Duration refreshTtl;

    public TokenStore(@Value("${icbtc.jwt.refresh-ttl-hours:8}") long refreshTtlHours) {
        this.refreshTtl = Duration.ofHours(refreshTtlHours);
    }

    public Duration refreshTtl() {
        return refreshTtl;
    }

    public String issueRefresh(String username) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        refreshByHash.put(hash(token), new RefreshSession(username, Instant.now().plus(refreshTtl)));
        purge();
        return token;
    }

    /** Validates and consumes a refresh token (rotation): the caller issues a new one. */
    public Optional<RefreshSession> consumeRefresh(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        RefreshSession session = refreshByHash.remove(hash(token));
        if (session == null || session.expiresAt().isBefore(Instant.now())) {
            return Optional.empty();
        }
        return Optional.of(session);
    }

    public void revokeRefresh(String token) {
        if (token != null) {
            refreshByHash.remove(hash(token));
        }
    }

    public void revokeJti(String jti, Instant expiresAt) {
        if (jti != null) {
            revokedJti.put(jti, expiresAt == null ? Instant.now().plus(Duration.ofHours(1)) : expiresAt);
        }
    }

    public boolean isRevoked(String jti) {
        return jti != null && revokedJti.containsKey(jti);
    }

    private void purge() {
        Instant now = Instant.now();
        refreshByHash.values().removeIf(s -> s.expiresAt().isBefore(now));
        revokedJti.values().removeIf(t -> t.isBefore(now));
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
