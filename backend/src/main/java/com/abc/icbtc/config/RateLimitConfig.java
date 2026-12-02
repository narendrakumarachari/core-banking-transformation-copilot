package com.abc.icbtc.config;

import com.abc.icbtc.security.RateLimitFilter;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the rate-limit filter as a servlet filter for
 * the login and knowledge-ask endpoints only. SecurityConfig is
 * intentionally untouched: this registration is separate from the Spring
 * Security filter chain.
 *
 * <p>The filter is also a {@code @Component} bean, so it is picked up by
 * MockMvc-based tests; Spring Boot registers a filter bean referenced by
 * a {@code FilterRegistrationBean} only once, so requests are not
 * double-counted in a real servlet container.
 */
@Configuration
public class RateLimitConfig {

    @Bean
    public FilterRegistrationBean<RateLimitFilter> rateLimitFilterRegistration(
            RateLimitFilter rateLimitFilter) {
        FilterRegistrationBean<RateLimitFilter> registration =
                new FilterRegistrationBean<>(rateLimitFilter);
        registration.addUrlPatterns("/api/v1/auth/login", "/api/v1/knowledge/ask");
        registration.setName("rateLimitFilter");
        registration.setOrder(1);
        return registration;
    }
}
