package com.abc.icbtc.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import com.abc.icbtc.common.ApiError;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Stateless JWT security. CSRF is disabled because this is a token-based API
 * with no browser session cookies.
 *
 * <p>Public: {@code /api/v1/auth/**} and the actuator health/info endpoints.
 * Admin-only: {@code /api/v1/admin/**} and creating/deactivating approval
 * delegations. Audit history: ADMINISTRATOR or COMPLIANCE_OFFICER.
 * Approval decisions (approve/reject) on recommendations, migration
 * mappings, API plans and test cases: ADMINISTRATOR, SOLUTION_ARCHITECT
 * or PROJECT_MANAGER.
 *
 * <h2>Role matrix — state-changing endpoints</h2>
 * <p>Read (GET) endpoints stay open to any authenticated role. Every POST /
 * DELETE below is restricted to the roles that need it; a role that is not
 * listed gets 403. ADMINISTRATOR is included everywhere a write is allowed,
 * because the admin operates the demo end to end.
 * <table>
 *   <tr><th>Endpoint</th><th>Roles</th><th>Why</th></tr>
 *   <tr><td>POST /api/v1/customers, POST /api/v1/customers/{id}/kyc</td>
 *       <td>ADMINISTRATOR, BUSINESS_ANALYST</td><td>Customer onboarding is analyst work.</td></tr>
 *   <tr><td>POST /api/v1/accounts, POST /api/v1/accounts/{id}/transactions,
 *       POST /api/v1/accounts/{id}/interest</td>
 *       <td>ADMINISTRATOR, DEVELOPER</td><td>Ledger operations are run by the developers who operate the demo core.</td></tr>
 *   <tr><td>POST /api/v1/loans, POST /api/v1/loans/{id}/repayments</td>
 *       <td>ADMINISTRATOR, BUSINESS_ANALYST, DEVELOPER</td><td>Lending operations: analysts originate, developers operate.</td></tr>
 *   <tr><td>POST /api/v1/knowledge/documents, POST /api/v1/knowledge/documents/upload</td>
 *       <td>ADMINISTRATOR, SOLUTION_ARCHITECT, DATA_ENGINEER</td><td>Knowledge ingestion (architects ingest, analysts do not).</td></tr>
 *   <tr><td>POST /api/v1/agents/{type}/run</td>
 *       <td>ADMINISTRATOR, SOLUTION_ARCHITECT, DATA_ENGINEER, QA_ENGINEER</td>
 *       <td>Agent runs consume AI and create review work; analysts, PMs and compliance do not trigger them.</td></tr>
 *   <tr><td>POST /api/v1/orchestrate</td>
 *       <td>ADMINISTRATOR, SOLUTION_ARCHITECT, DATA_ENGINEER</td><td>Orchestration drives several agents at once.</td></tr>
 *   <tr><td>POST /api/v1/validations/run</td>
 *       <td>ADMINISTRATOR, QA_ENGINEER, DATA_ENGINEER</td><td>Demo validations are QA work.</td></tr>
 *   <tr><td>POST /api/v1/schemas/parse, POST /api/v1/schemas/compare</td>
 *       <td>ADMINISTRATOR, DATA_ENGINEER, SOLUTION_ARCHITECT</td><td>Schema work is data-engineering / architecture.</td></tr>
 *   <tr><td>POST /api/v1/migration/code-templates</td>
 *       <td>ADMINISTRATOR, DATA_ENGINEER, SOLUTION_ARCHITECT</td><td>Code generation is data-engineering / architecture.</td></tr>
 *   <tr><td>POST /api/v1/migration/mappings/{id}/request-clarification</td>
 *       <td>ADMINISTRATOR, SOLUTION_ARCHITECT, PROJECT_MANAGER</td><td>A review action, like approve/reject.</td></tr>
 *   <tr><td>POST /api/v1/knowledge/ask, POST /api/v1/knowledge/feedback</td>
 *       <td>any authenticated role</td><td>Asking and giving feedback are read-side actions, not state changes to the platform.</td></tr>
 * </table>
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    /** P2 SSO filter; injected by setter so existing constructor wiring is unchanged. */
    private OidcTokenFilter oidcTokenFilter = new OidcTokenFilter("", "roles");

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setOidcTokenFilter(OidcTokenFilter oidcTokenFilter) {
        this.oidcTokenFilter = oidcTokenFilter;
    }

    /** Keep the OIDC filter out of the plain servlet chain: it runs only inside Spring Security. */
    @org.springframework.context.annotation.Bean
    public org.springframework.boot.web.servlet.FilterRegistrationBean<OidcTokenFilter> oidcFilterRegistration(
            OidcTokenFilter filter) {
        var registration = new org.springframework.boot.web.servlet.FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }
    private final UserDetailsService userDetailsService;
    private final ObjectMapper objectMapper;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
                          UserDetailsService userDetailsService,
                          ObjectMapper objectMapper) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.userDetailsService = userDetailsService;
        this.objectMapper = objectMapper;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Unauthenticated requests get 401 (not Spring Security's
                // default 403) so API clients can distinguish "log in" from
                // "authenticated but not allowed".
                // The access-denied handler writes the 403 itself (setStatus,
                // not sendError): the default handler's sendError(403) triggers
                // an error dispatch to /error, which the security chain
                // re-secures without authentication and overwrites with 401.
                // Writing the ApiError body directly keeps the 403 — and keeps
                // the error format consistent with GlobalExceptionHandler.
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
                        .accessDeniedHandler((request, response, accessDeniedException) -> {
                            response.setStatus(HttpStatus.FORBIDDEN.value());
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            ApiError error = new ApiError(Instant.now(),
                                    HttpStatus.FORBIDDEN.value(), "Forbidden",
                                    "You do not have permission to perform this action",
                                    request.getRequestURI());
                            objectMapper.writeValue(response.getOutputStream(), error);
                        }))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/v1/auth/**").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                        // the OpenAPI spec and Swagger UI are
                        // public documentation of the API surface, not data;
                        // every endpoint they describe still requires its JWT.
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui.html",
                                "/swagger-ui/**").permitAll()
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMINISTRATOR")
                        .requestMatchers(HttpMethod.POST, "/api/v1/approvals/delegations")
                        .hasRole("ADMINISTRATOR")
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/approvals/delegations/**")
                        .hasRole("ADMINISTRATOR")
                        .requestMatchers("/api/v1/audit/**")
                        .hasAnyRole("ADMINISTRATOR", "COMPLIANCE_OFFICER")
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/recommendations/*/approve",
                                "/api/v1/recommendations/*/reject",
                                "/api/v1/migration/mappings/*/approve",
                                "/api/v1/migration/mappings/*/reject",
                                "/api/v1/migration/mappings/*/request-clarification",
                                "/api/v1/api-plans/*/approve",
                                "/api/v1/api-plans/*/reject",
                                "/api/v1/test-cases/*/approve",
                                "/api/v1/test-cases/*/reject")
                        .hasAnyRole("ADMINISTRATOR", "SOLUTION_ARCHITECT", "PROJECT_MANAGER")
                        // least privilege on state-changing endpoints.
                        // GETs stay open to any authenticated role.
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/customers",
                                "/api/v1/customers/*/kyc")
                        .hasAnyRole("ADMINISTRATOR", "BUSINESS_ANALYST")
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/accounts",
                                "/api/v1/accounts/*/transactions",
                                "/api/v1/accounts/*/interest")
                        .hasAnyRole("ADMINISTRATOR", "DEVELOPER")
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/loans",
                                "/api/v1/loans/*/repayments")
                        .hasAnyRole("ADMINISTRATOR", "BUSINESS_ANALYST", "DEVELOPER")
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/knowledge/documents",
                                "/api/v1/knowledge/documents/upload")
                        .hasAnyRole("ADMINISTRATOR", "SOLUTION_ARCHITECT", "DATA_ENGINEER")
                        // Agent runs: single-segment agent type, so "*" (not "**":
                        // a mid-pattern "**" is rejected by PathPatternParser).
                        .requestMatchers(HttpMethod.POST, "/api/v1/agents/*/run")
                        .hasAnyRole("ADMINISTRATOR", "SOLUTION_ARCHITECT", "DATA_ENGINEER",
                                "QA_ENGINEER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/orchestrate")
                        .hasAnyRole("ADMINISTRATOR", "SOLUTION_ARCHITECT", "DATA_ENGINEER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/validations/run")
                        .hasAnyRole("ADMINISTRATOR", "QA_ENGINEER", "DATA_ENGINEER")
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/schemas/parse",
                                "/api/v1/schemas/compare")
                        .hasAnyRole("ADMINISTRATOR", "DATA_ENGINEER", "SOLUTION_ARCHITECT")
                        .requestMatchers(HttpMethod.POST, "/api/v1/migration/code-templates")
                        .hasAnyRole("ADMINISTRATOR", "DATA_ENGINEER", "SOLUTION_ARCHITECT")
                        // AI capabilities.
                        .requestMatchers(HttpMethod.POST, "/api/v1/copilot/run", "/api/v1/requirements/analyze")
                        .hasAnyRole("ADMINISTRATOR", "BUSINESS_ANALYST", "SOLUTION_ARCHITECT", "PROJECT_MANAGER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/requirements/*/decision")
                        .hasAnyRole("ADMINISTRATOR", "SOLUTION_ARCHITECT", "PROJECT_MANAGER", "COMPLIANCE_OFFICER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/migration/infer")
                        .hasAnyRole("ADMINISTRATOR", "DATA_ENGINEER", "SOLUTION_ARCHITECT")
                        .requestMatchers(HttpMethod.POST, "/api/v1/testing/generate")
                        .hasAnyRole("ADMINISTRATOR", "QA_ENGINEER", "BUSINESS_ANALYST")
                        .anyRequest().authenticated())
                .authenticationProvider(authenticationProvider())
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                // P2 SSO: also accept OIDC tokens from the configured IdP (inactive unless configured).
                .addFilterAfter(oidcTokenFilter, JwtAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder());
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
