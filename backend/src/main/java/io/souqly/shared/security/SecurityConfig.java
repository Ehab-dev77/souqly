package io.souqly.shared.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.souqly.shared.error.ApiError;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtFilter;
    private final ObjectMapper objectMapper;
    private final List<String> allowedOrigins;

    public SecurityConfig(JwtAuthenticationFilter jwtFilter,
                          ObjectMapper objectMapper,
                          @org.springframework.beans.factory.annotation.Value(
                                  "${souqly.cors.allowed-origins:http://localhost:4200}")
                          List<String> allowedOrigins) {
        this.jwtFilter = jwtFilter;
        this.objectMapper = objectMapper;
        this.allowedOrigins = allowedOrigins;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    /**
     * Browsing is public; anything that writes needs an account.
     *
     * <p>The method matters as much as the path: {@code GET /api/listings} is the public search
     * while {@code POST /api/listings} posts an ad, and they are the same path.
     */
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login")
                            .permitAll()
                        // Declared before the public wildcard below: "/api/listings/*" would
                        // otherwise match "/api/listings/mine" and expose one seller's drafts.
                        .requestMatchers(HttpMethod.GET, "/api/listings/mine")
                            .authenticated()
                        .requestMatchers(HttpMethod.GET,
                                "/api/listings", "/api/listings/*", "/api/categories/**",
                                "/api/images/**", "/actuator/health")
                            .permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
                            .permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(h -> h
                        .authenticationEntryPoint((request, response, e) -> write(
                                response, request.getRequestURI(), HttpStatus.UNAUTHORIZED,
                                "UNAUTHENTICATED", "Sign in to continue"))
                        .accessDeniedHandler((request, response, e) -> write(
                                response, request.getRequestURI(), HttpStatus.FORBIDDEN,
                                "ACCESS_DENIED", "You do not have permission to do this")))
                .httpBasic(b -> b.disable())
                .formLogin(f -> f.disable())
                .build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        // The Angular app runs on another origin, so the browser needs these explicitly.
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        source.registerCorsConfiguration("/images/**", config);
        return source;
    }

    private void write(jakarta.servlet.http.HttpServletResponse response, String path,
                       HttpStatus status, String code, String message) throws java.io.IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getOutputStream(),
                ApiError.of(status.value(), code, message, path));
    }
}
