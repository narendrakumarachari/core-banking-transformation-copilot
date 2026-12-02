package com.abc.icbtc.notification;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;

/** Notification-service authorization: users read their own notifications; admins see delivery stats. */
final class ServiceRules {

    private ServiceRules() {
    }

    static AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry apply(
            AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry a) {
        return a.requestMatchers("/api/v1/notifications/admin/**").hasRole("ADMINISTRATOR");
    }
}
