package com.abc.icbtc.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

/** Rate-limit keying behind the API gateway. */
class RateLimitClientAddressTest {

    private static MockHttpServletRequest request(String remote, String xff) {
        MockHttpServletRequest r = new MockHttpServletRequest();
        r.setRemoteAddr(remote);
        if (xff != null) {
            r.addHeader("X-Forwarded-For", xff);
        }
        return r;
    }

    @Test
    void directClientsAreKeyedOnTheirOwnAddressAndCannotSpoofTheHeader() {
        assertThat(RateLimitFilter.clientAddress(request("203.0.113.9", "1.2.3.4"))).isEqualTo("203.0.113.9");
    }

    @Test
    void behindTheLocalGatewayTheRightmostRealClientIsUsed() {
        // phone -> dev tunnel (appends the phone's IP) -> vite -> gateway (appends 127.0.0.1) -> core
        assertThat(RateLimitFilter.clientAddress(request("127.0.0.1", "198.51.100.7, 127.0.0.1")))
                .isEqualTo("198.51.100.7");
        // A client-injected fake entry on the left is ignored.
        assertThat(RateLimitFilter.clientAddress(request("127.0.0.1", "6.6.6.6, 198.51.100.7, 127.0.0.1")))
                .isEqualTo("198.51.100.7");
        // Local browser through the gateway only: stays loopback.
        assertThat(RateLimitFilter.clientAddress(request("127.0.0.1", "127.0.0.1"))).isEqualTo("127.0.0.1");
    }
}
