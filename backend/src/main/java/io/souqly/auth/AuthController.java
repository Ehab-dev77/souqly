package io.souqly.auth;

import io.souqly.auth.dto.AuthResponse;
import io.souqly.auth.dto.LoginRequest;
import io.souqly.auth.dto.RegisterRequest;
import io.souqly.auth.dto.UpdateProfileRequest;
import io.souqly.shared.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Authentication")
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @Operation(summary = "Create an account and return an access token")
    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @Operation(summary = "Exchange credentials for an access token")
    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request,
                              HttpServletRequest httpRequest) {
        // Behind nginx this is the client's address, not the proxy's: see
        // server.forward-headers-strategy in application.yml.
        return authService.login(request, httpRequest.getRemoteAddr());
    }

    @Operation(summary = "The signed-in account")
    @GetMapping("/me")
    public AuthResponse.Account me(@AuthenticationPrincipal AuthenticatedUser user) {
        return authService.currentAccount(user.id());
    }

    @Operation(summary = "Update display name and phone")
    @PutMapping("/me")
    public AuthResponse.Account updateProfile(@AuthenticationPrincipal AuthenticatedUser user,
                                              @Valid @RequestBody UpdateProfileRequest request) {
        return authService.updateProfile(user.id(), request);
    }
}
