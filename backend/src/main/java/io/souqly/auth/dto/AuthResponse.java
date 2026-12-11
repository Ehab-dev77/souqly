package io.souqly.auth.dto;

public record AuthResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        Account account
) {

    public record Account(Long id, String email, String displayName, String phone, String role) {
    }
}
