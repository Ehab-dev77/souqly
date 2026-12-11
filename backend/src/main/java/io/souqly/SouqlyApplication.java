package io.souqly;

import io.souqly.media.StorageProperties;
import io.souqly.shared.security.JwtProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Souqly is a classifieds platform, built deliberately as one deployable application rather
 * than as a set of services.
 *
 * <p>The packages below ({@code auth}, {@code catalog}, {@code listing}, {@code media},
 * {@code favorite}) are the module boundaries: each owns its entities and exposes a service,
 * and none reaches into another's repositories. If one of them ever needed to scale or deploy
 * on its own, that boundary is where it would be cut — but splitting a system this size into
 * services would add network calls and distributed transactions to buy nothing.
 */
@EnableScheduling
@EnableConfigurationProperties({JwtProperties.class, StorageProperties.class})
@SpringBootApplication
public class SouqlyApplication {

    public static void main(String[] args) {
        SpringApplication.run(SouqlyApplication.class, args);
    }
}
