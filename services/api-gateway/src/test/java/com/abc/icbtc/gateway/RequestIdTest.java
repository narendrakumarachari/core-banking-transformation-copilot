package com.abc.icbtc.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.servlet.function.ServerRequest;

/** The gateway assigns or keeps a safe X-Request-Id for cross-service tracing. */
class RequestIdTest {

    private static String idFor(String incoming) {
        MockHttpServletRequest servlet = new MockHttpServletRequest("GET", "/api/v1/ai/status");
        if (incoming != null) {
            servlet.addHeader("X-Request-Id", incoming);
        }
        ServerRequest request = ServerRequest.create(servlet, List.of(new StringHttpMessageConverter()));
        return ApiGatewayApplication.requestId().apply(request).headers().firstHeader("X-Request-Id");
    }

    @Test
    void keepsAValidIncomingId() {
        assertThat(idFor("abc-123")).isEqualTo("abc-123");
    }

    @Test
    void replacesMissingOrUnsafeIds() {
        assertThat(idFor(null)).hasSize(36);
        assertThat(idFor("bad id\r\ninjected")).isNotEqualTo("bad id\r\ninjected").hasSize(36);
    }
}
