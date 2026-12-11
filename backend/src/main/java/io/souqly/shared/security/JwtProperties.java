package io.souqly.shared.security;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Validated
@ConfigurationProperties(prefix = "souqly.jwt")
public record JwtProperties(
        @NotBlank(message = "is not set: provide SOUQLY_JWT_SECRET, e.g. openssl rand -base64 48")
        String secret,
        Duration accessTokenTtl) {

    public JwtProperties {
        if (accessTokenTtl == null) {
            accessTokenTtl = Duration.ofHours(2);
        }
    }
}
