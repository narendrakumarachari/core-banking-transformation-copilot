package com.abc.icbtc.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Optional enterprise SSO (P2: OIDC/SSO). When {@code icbtc.oidc.issuer-uri}
 * (env {@code ICBTC_OIDC_ISSUER_URI}) is set, bearer tokens issued by that
 * identity provider (Entra ID, Okta, Keycloak, ...) are accepted in addition to
 * the platform's own demo JWTs: the signature is verified against the IdP's
 * published keys, issuer and expiry are checked, and the platform role is
 * taken from the configured claim ({@code icbtc.oidc.roles-claim}, default
 * {@code roles}; values must match the platform role names, e.g.
 * BUSINESS_ANALYST). Unset (the default), this filter does nothing.
 */
@Component
public class OidcTokenFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(OidcTokenFilter.class);
    private static final Set<String> ROLES = Set.of("ADMINISTRATOR", "BUSINESS_ANALYST", "SOLUTION_ARCHITECT",
            "DEVELOPER", "DATA_ENGINEER", "QA_ENGINEER", "PROJECT_MANAGER", "COMPLIANCE_OFFICER");

    private final String issuer;
    private final String rolesClaim;
    private volatile JwtDecoder decoder;

    public OidcTokenFilter(@Value("${icbtc.oidc.issuer-uri:}") String issuer,
                           @Value("${icbtc.oidc.roles-claim:roles}") String rolesClaim) {
        this.issuer = issuer == null ? "" : issuer.trim();
        this.rolesClaim = rolesClaim;
    }

    public boolean enabled() {
        return !issuer.isEmpty();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (enabled() && SecurityContextHolder.getContext().getAuthentication() == null
                && header != null && header.startsWith("Bearer ")) {
            try {
                Jwt jwt = decoder().decode(header.substring(7));
                String role = role(jwt.getClaim(rolesClaim));
                if (role != null) {
                    String user = jwt.getClaimAsString("preferred_username") != null
                            ? jwt.getClaimAsString("preferred_username") : jwt.getSubject();
                    SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                            user, null, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
                }
            } catch (RuntimeException ex) {
                log.debug("OIDC token rejected ({})", ex.getClass().getSimpleName());
            }
        }
        chain.doFilter(request, response);
    }

    private JwtDecoder decoder() {
        if (decoder == null) {
            synchronized (this) {
                if (decoder == null) {
                    decoder = JwtDecoders.fromIssuerLocation(issuer);
                }
            }
        }
        return decoder;
    }

    private static String role(Object claim) {
        if (claim instanceof String s && ROLES.contains(s)) {
            return s;
        }
        if (claim instanceof Collection<?> c) {
            return c.stream().map(String::valueOf).filter(ROLES::contains).findFirst().orElse(null);
        }
        return null;
    }
}
