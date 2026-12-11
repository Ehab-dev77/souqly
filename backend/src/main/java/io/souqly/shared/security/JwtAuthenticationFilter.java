package io.souqly.shared.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Reads the bearer token and populates the security context.
 *
 * <p>A bad token is not rejected here. The filter simply leaves the request anonymous and lets
 * the authorization rules decide: that way a public endpoint still works when a client sends a
 * stale token, which is the common case for a browser with an expired session.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

    private final JwtService jwtService;
    private final AccountStatus accountStatus;

    public JwtAuthenticationFilter(JwtService jwtService, AccountStatus accountStatus) {
        this.jwtService = jwtService;
        this.accountStatus = accountStatus;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String token = bearerToken(request);

        if (token != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            try {
                AuthenticatedUser user = jwtService.verify(token);
                if (!accountStatus.isActive(user.id())) {
                    // A valid signature on a disabled account. Treated like any other unusable
                    // token: the request goes on anonymously, so a protected endpoint answers 401
                    // and the app signs the user out.
                    throw new InvalidTokenException("Account " + user.id() + " is not active", null);
                }
                var authorities = List.of(new SimpleGrantedAuthority("ROLE_" + user.role()));
                SecurityContextHolder.getContext().setAuthentication(
                        new UsernamePasswordAuthenticationToken(user, null, authorities));
            } catch (InvalidTokenException e) {
                log.debug("Ignoring invalid token on {}: {}", request.getRequestURI(), e.getMessage());
            }
        }

        try {
            filterChain.doFilter(request, response);
        } finally {
            // Threads are pooled, so a context left behind would authenticate the next request.
            SecurityContextHolder.clearContext();
        }
    }

    private String bearerToken(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith("Bearer ")) {
            return null;
        }
        String token = header.substring(7).trim();
        return token.isEmpty() ? null : token;
    }
}
