package io.souqly.shared.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JwtAuthenticationFilterTest {

    private final JwtService jwt = new JwtService(
            new JwtProperties("unit-test-secret-long-enough-for-hs256", Duration.ofHours(1)));
    private final AccountStatus accountStatus = mock(AccountStatus.class);
    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwt, accountStatus);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("a valid token for an active account authenticates the request")
    void activeAccount() throws Exception {
        when(accountStatus.isActive(7L)).thenReturn(true);

        assertThat(authenticationSeenDownstream(tokenFor(7L))).isNotNull()
                .extracting(Authentication::getPrincipal)
                .extracting("id").isEqualTo(7L);
    }

    @Test
    @DisplayName("a valid token for a disabled account leaves the request anonymous")
    void disabledAccount() throws Exception {
        when(accountStatus.isActive(7L)).thenReturn(false);

        assertThat(authenticationSeenDownstream(tokenFor(7L)))
                .as("a disabled account's token must stop working at once, not when it expires")
                .isNull();
    }

    private String tokenFor(Long userId) {
        return jwt.issue(userId, "ahmed@example.com", "Ahmed", "MEMBER");
    }

    /** Runs the filter and captures what the rest of the chain would see. */
    private Authentication authenticationSeenDownstream(String token) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/auth/me");
        request.addHeader("Authorization", "Bearer " + token);
        AtomicReference<Authentication> seen = new AtomicReference<>();

        filter.doFilter(request, new MockHttpServletResponse(),
                (req, res) -> seen.set(SecurityContextHolder.getContext().getAuthentication()));
        return seen.get();
    }
}
