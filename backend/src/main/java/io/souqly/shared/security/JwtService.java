package io.souqly.shared.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Map;

/** Issues and verifies the HS256 access tokens. */
@Service
public class JwtService {

    private static final String CLAIM_ROLE = "role";
    private static final String CLAIM_NAME = "name";
    private static final String CLAIM_EMAIL = "email";

    private final SecretKey key;
    private final Duration ttl;

    public JwtService(JwtProperties properties) {
        if (properties.secret().contains("change-me")) {
            // The placeholder from an older .env.example. Starting with it would mean every token
            // is signed with a key that is printed in the repository.
            throw new IllegalArgumentException(
                    "souqly.jwt.secret is still the example placeholder. Set SOUQLY_JWT_SECRET to a "
                            + "random value, for example the output of: openssl rand -base64 48");
        }
        byte[] secret = properties.secret().getBytes(StandardCharsets.UTF_8);
        if (secret.length < 32) {
            throw new IllegalArgumentException(
                    "souqly.jwt.secret must be at least 32 bytes for HS256, got " + secret.length);
        }
        this.key = Keys.hmacShaKeyFor(secret);
        this.ttl = properties.accessTokenTtl();
    }

    public String issue(Long userId, String email, String displayName, String role) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                // The email is a claim of its own. It used to ride in "aud", which names who the
                // token is meant for (this API), not who it is about; a library or gateway that
                // checks the audience would reject every token.
                .claims(Map.of(CLAIM_ROLE, role, CLAIM_NAME, displayName, CLAIM_EMAIL, email))
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(ttl)))
                .signWith(key)
                .compact();
    }

    /**
     * @throws InvalidTokenException when the token is malformed, expired or signed elsewhere
     */
    public AuthenticatedUser verify(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            String email = claims.get(CLAIM_EMAIL, String.class);
            if (email == null && claims.getAudience() != null && !claims.getAudience().isEmpty()) {
                // A token issued before the email had its own claim. Tokens live two hours, so
                // this fallback can be deleted once a release has been out that long.
                email = claims.getAudience().iterator().next();
            }

            return new AuthenticatedUser(
                    Long.valueOf(claims.getSubject()),
                    email,
                    String.valueOf(claims.get(CLAIM_NAME)),
                    String.valueOf(claims.get(CLAIM_ROLE)));

        } catch (ExpiredJwtException e) {
            throw new InvalidTokenException("Your session has expired, please sign in again", e);
        } catch (JwtException | IllegalArgumentException | NullPointerException e) {
            throw new InvalidTokenException("Access token is not valid", e);
        }
    }

    public long ttlSeconds() {
        return ttl.toSeconds();
    }
}
