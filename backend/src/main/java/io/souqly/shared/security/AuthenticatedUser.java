package io.souqly.shared.security;

/**
 * The caller's identity, taken from a verified token. Injected into controllers with
 * {@code @AuthenticationPrincipal}.
 */
public record AuthenticatedUser(Long id, String email, String displayName, String role) {

    public boolean isAdmin() {
        return "ADMIN".equals(role);
    }

    /** @return true when this user owns the resource, or is an administrator. */
    public boolean canManage(Long ownerId) {
        return isAdmin() || (ownerId != null && ownerId.equals(id));
    }
}
