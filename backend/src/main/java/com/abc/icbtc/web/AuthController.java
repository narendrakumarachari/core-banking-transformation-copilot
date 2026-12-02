package com.abc.icbtc.web;

import com.abc.icbtc.domain.User;
import com.abc.icbtc.repository.UserRepository;
import com.abc.icbtc.security.JwtService;
import com.abc.icbtc.security.TokenStore;
import com.abc.icbtc.service.AuthService;
import com.abc.icbtc.web.dto.LoginRequest;
import com.abc.icbtc.web.dto.LoginResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authentication. login also sets an HttpOnly, SameSite=Strict refresh
 * cookie scoped to {@code /api/v1/auth}; {@code /refresh} rotates it and
 * returns a fresh short-lived access token; {@code /logout} revokes both the
 * access token (by jti) and the refresh token.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    static final String REFRESH_COOKIE = "icbtc_refresh";

    private final AuthService authService;
    private final TokenStore tokenStore;
    private final JwtService jwtService;
    private final UserRepository users;
    private final UserDetailsService userDetailsService;

    public AuthController(AuthService authService, TokenStore tokenStore, JwtService jwtService,
                          UserRepository users, UserDetailsService userDetailsService) {
        this.authService = authService;
        this.tokenStore = tokenStore;
        this.jwtService = jwtService;
        this.users = users;
        this.userDetailsService = userDetailsService;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request,
                                               HttpServletRequest http) {
        LoginResponse response = authService.login(request);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshCookie(tokenStore.issueRefresh(response.username()), http))
                .body(response);
    }

    @PostMapping("/refresh")
    public ResponseEntity<?> refresh(@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken,
                                     HttpServletRequest http) {
        var session = tokenStore.consumeRefresh(refreshToken);
        if (session.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .header(HttpHeaders.SET_COOKIE, clearCookie(http))
                    .body(Map.of("message", "Session expired. Please sign in again."));
        }
        User user = users.findByUsername(session.get().username()).orElse(null);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "Unknown user"));
        }
        String access = jwtService.generateToken(userDetailsService.loadUserByUsername(user.getUsername()),
                user.getRole().name());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshCookie(tokenStore.issueRefresh(user.getUsername()), http))
                .body(new LoginResponse(access, user.getUsername(), user.getRole().name(),
                        jwtService.getExpirationMs() / 1000));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken,
                                       HttpServletRequest http) {
        tokenStore.revokeRefresh(refreshToken);
        String header = http.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith("Bearer ")) {
            try {
                String token = header.substring(7);
                tokenStore.revokeJti(jwtService.extractJti(token), jwtService.extractExpiration(token).toInstant());
            } catch (RuntimeException ignored) {
                // An invalid or expired token needs no revocation.
            }
        }
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, clearCookie(http)).build();
    }

    private String refreshCookie(String value, HttpServletRequest http) {
        return ResponseCookie.from(REFRESH_COOKIE, value).httpOnly(true).secure(isSecure(http)).sameSite("Strict")
                .path("/api/v1/auth").maxAge(tokenStore.refreshTtl()).build().toString();
    }

    private String clearCookie(HttpServletRequest http) {
        return ResponseCookie.from(REFRESH_COOKIE, "").httpOnly(true).secure(isSecure(http)).sameSite("Strict")
                .path("/api/v1/auth").maxAge(0).build().toString();
    }

    /** Secure when the browser reached us over HTTPS (dev tunnel / gateway set X-Forwarded-Proto). */
    private static boolean isSecure(HttpServletRequest http) {
        return http.isSecure() || "https".equalsIgnoreCase(http.getHeader("X-Forwarded-Proto"));
    }
}
