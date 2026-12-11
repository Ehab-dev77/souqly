package io.souqly.shared.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-long-enough-for-hs256";

    private final JwtService service = new JwtService(new JwtProperties(SECRET, Duration.ofHours(1)));

    @Test
    @DisplayName("the email travels in its own claim, and the audience is left alone")
    void emailIsNotTheAudience() {
        String token = service.issue(7L, "ahmed@example.com", "Ahmed", "MEMBER");

        Claims claims = Jwts.parser().verifyWith(key()).build().parseSignedClaims(token).getPayload();
        assertThat(claims.get("email", String.class)).isEqualTo("ahmed@example.com");
        assertThat(claims.getAudience()).isNullOrEmpty();

        AuthenticatedUser user = service.verify(token);
        assertThat(user.id()).isEqualTo(7L);
        assertThat(user.email()).isEqualTo("ahmed@example.com");
        assertThat(user.role()).isEqualTo("MEMBER");
    }

    @Test
    @DisplayName("a token issued before the change, with the email in aud, still verifies")
    void legacyTokenStillAccepted() {
        Instant now = Instant.now();
        String legacy = Jwts.builder()
                .subject("7")
                .claim("role", "MEMBER")
                .claim("name", "Ahmed")
                .audience().add("ahmed@example.com").and()
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(600)))
                .signWith(key())
                .compact();

        assertThat(service.verify(legacy).email()).isEqualTo("ahmed@example.com");
    }

    @Test
    @DisplayName("the old example placeholder is refused at start-up, not used as a key")
    void placeholderSecretRefused() {
        assertThatThrownBy(() -> new JwtService(new JwtProperties(
                "local-development-secret-change-me-32bytes", Duration.ofHours(1))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SOUQLY_JWT_SECRET");
    }

    private static javax.crypto.SecretKey key() {
        return Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
    }
}
