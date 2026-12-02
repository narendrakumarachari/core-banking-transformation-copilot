package com.abc.icbtc.notification;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Stateless JWT security shared by every ICBTC microservice: tokens are issued
 * by core-banking-service (HS256, secret ICBTC_JWT_SECRET) and verified here
 * locally, so this service applies the same users and roles without calling
 * the core on every request. The X-Request-Id from the API gateway is put in
 * the logging MDC as traceId (cross-service tracing).
 */
@Configuration
public class JwtSecurityConfig {

    private final SecretKey key;

    public JwtSecurityConfig(@Value("${icbtc.jwt.secret:}") String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("ICBTC_JWT_SECRET is not set (same value as core-banking-service).");
        }
        this.key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret.trim()));
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.csrf(c -> c.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> rules(a
                        .requestMatchers("/actuator/health", "/actuator/info").permitAll()))
                .addFilterBefore(new JwtFilter(), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /** Service-specific authorization rules; everything else needs a valid token. */
    private org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer<HttpSecurity>
            .AuthorizationManagerRequestMatcherRegistry rules(
            org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer<HttpSecurity>
                    .AuthorizationManagerRequestMatcherRegistry a) {
        return ServiceRules.apply(a).anyRequest().authenticated();
    }

    private final class JwtFilter extends OncePerRequestFilter {
        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            String rid = request.getHeader("X-Request-Id");
            MDC.put("traceId", rid == null || rid.isBlank() ? UUID.randomUUID().toString() : rid);
            String header = request.getHeader("Authorization");
            if (header != null && header.startsWith("Bearer ")) {
                try {
                    Claims claims = Jwts.parser().verifyWith(key).build()
                            .parseSignedClaims(header.substring(7)).getPayload();
                    String role = claims.get("role", String.class);
                    var auth = new UsernamePasswordAuthenticationToken(claims.getSubject(), null,
                            role == null ? List.of() : List.of(new SimpleGrantedAuthority("ROLE_" + role)));
                    SecurityContextHolder.getContext().setAuthentication(auth);
                } catch (RuntimeException ex) {
                    SecurityContextHolder.clearContext();
                }
            }
            try {
                chain.doFilter(request, response);
            } finally {
                MDC.remove("traceId");
            }
        }
    }
}
