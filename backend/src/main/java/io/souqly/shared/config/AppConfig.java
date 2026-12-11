package io.souqly.shared.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
@EnableCaching
public class AppConfig {

    /** Injected rather than calling {@code Instant.now()} inline, so tests can fix the time. */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    /**
     * The only cached thing is the category tree: a few dozen rows that change when someone edits
     * a migration. An in-process map is the right size of tool for that — Redis is used here for
     * the view-count buffer, where the data genuinely must be shared between instances.
     */
    @Bean
    public CacheManager cacheManager() {
        return new ConcurrentMapCacheManager("categoryTree");
    }

    @Bean
    public OpenAPI souqlyOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Souqly API")
                .version("1.0.0")
                .description("Classifieds platform: search, post and manage adverts."));
    }
}
