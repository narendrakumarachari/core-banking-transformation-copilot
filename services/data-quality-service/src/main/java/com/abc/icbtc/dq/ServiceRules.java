package com.abc.icbtc.dq;

import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;

/** Data-quality authorization: everyone signed in can read; running migrations is restricted. */
final class ServiceRules {

    private ServiceRules() {
    }

    static AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry apply(
            AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry a) {
        return a.requestMatchers(HttpMethod.POST, "/api/v1/data-quality/**")
                .hasAnyRole("ADMINISTRATOR", "DATA_ENGINEER", "SOLUTION_ARCHITECT");
    }
}
