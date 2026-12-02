package com.abc.icbtc.service;

import com.abc.icbtc.domain.User;
import com.abc.icbtc.repository.UserRepository;
import com.abc.icbtc.security.JwtService;
import com.abc.icbtc.web.dto.LoginRequest;
import com.abc.icbtc.web.dto.LoginResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

/** Authenticates a user against the database and issues a JWT. */
@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public AuthService(AuthenticationManager authenticationManager,
                       JwtService jwtService,
                       UserRepository userRepository,
                       AuditService auditService) {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    public LoginResponse login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username(), request.password()));
        UserDetails userDetails = (UserDetails) authentication.getPrincipal();
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalStateException("Authenticated user not found"));
        String token = jwtService.generateToken(userDetails, user.getRole().name());
        auditService.recordLogin(user.getUsername());
        return new LoginResponse(token, user.getUsername(), user.getRole().name(),
                jwtService.getExpirationMs() / 1000);
    }
}
