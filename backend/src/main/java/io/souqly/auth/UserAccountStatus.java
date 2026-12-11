package io.souqly.auth;

import io.souqly.shared.security.AccountStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Looks the flag up on each request: one primary-key read of a single column. Caching it would
 * save that read at the price of a disabled account staying usable for as long as the cache
 * entry lives, which is the very gap this check exists to close.
 */
@Component
class UserAccountStatus implements AccountStatus {

    private final UserRepository users;

    UserAccountStatus(UserRepository users) {
        this.users = users;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isActive(Long userId) {
        return userId != null && users.findEnabledById(userId).orElse(false);
    }
}
