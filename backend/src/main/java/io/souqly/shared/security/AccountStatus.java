package io.souqly.shared.security;

/**
 * Whether an account may still act. Asked on every authenticated request, because a token
 * proves who the caller was when it was issued, not that the account is still allowed in.
 *
 * <p>Implemented by the auth module, which owns accounts; the security plumbing here only
 * depends on this one method, the same way the listing module reaches favourites.
 */
public interface AccountStatus {

    /** @return false when the account is disabled or no longer exists */
    boolean isActive(Long userId);
}
