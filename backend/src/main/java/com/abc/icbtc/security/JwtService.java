package com.abc.icbtc.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import java.util.Date;
import javax.crypto.SecretKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

/**
 * Issues and validates JWTs (HMAC-SHA).
 *
 * <p>The signing secret comes from the {@code ICBTC_JWT_SECRET} environment
 * variable (Base64-encoded, at least 256 bits) and is REQUIRED:
 * the application fails fast at startup with a clear message when
 * it is unset, instead of falling back to any hard-coded secret. There is
 * no default secret anywhere in the codebase.
 */
@Service
public class JwtService {

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);

    private final String configuredSecret;
    private final long expirationMs;
    private SecretKey signingKey;

    public JwtService(
            @Value("${icbtc.jwt.secret:}") String configuredSecret,
            @Value("${icbtc.jwt.expiration-ms:3600000}") long expirationMs) {
        this.configuredSecret = configuredSecret;
        this.expirationMs = expirationMs;
    }

    @PostConstruct
    void init() {
        if (configuredSecret == null || configuredSecret.isBlank()) {
            throw new IllegalStateException(
                    "ICBTC_JWT_SECRET is not set. Set the ICBTC_JWT_SECRET environment "
                    + "variable to a Base64-encoded HMAC secret of at least 256 bits "
                    + "(generate one with: openssl rand -base64 32). The application "
                    + "refuses to start without it — there is no default secret.");
        }
        try {
            signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(configuredSecret.trim()));
        } catch (RuntimeException ex) {
            throw new IllegalStateException(
                    "ICBTC_JWT_SECRET is not a valid Base64-encoded HMAC secret of at "
                    + "least 256 bits. Generate one with: openssl rand -base64 32.", ex);
        }
        log.info("JwtService initialised (secret from ICBTC_JWT_SECRET)");
    }

    public String generateToken(UserDetails userDetails, String role) {
        Date now = new Date();
        return Jwts.builder()
                .subject(userDetails.getUsername())
                .claim("role", role)
                .id(java.util.UUID.randomUUID().toString())
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expirationMs))
                .signWith(signingKey)
                .compact();
    }

    public String extractUsername(String token) {
        return extractAllClaims(token).getSubject();
    }

    public String extractRole(String token) {
        return extractAllClaims(token).get("role", String.class);
    }

    public boolean isValid(String token, UserDetails userDetails) {
        Claims claims = extractAllClaims(token);
        if (revocations != null && revocations.isRevoked(claims.getId())) {
            return false;
        }
        return claims.getSubject().equals(userDetails.getUsername())
                && !extractAllClaims(token).getExpiration().before(new Date());
    }

    /** revoked token ids (logout). Optional so unit tests can build the service alone. */
    private TokenStore revocations;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setRevocations(TokenStore revocations) {
        this.revocations = revocations;
    }

    public String extractJti(String token) {
        return extractAllClaims(token).getId();
    }

    public Date extractExpiration(String token) {
        return extractAllClaims(token).getExpiration();
    }

    public long getExpirationMs() {
        return expirationMs;
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
