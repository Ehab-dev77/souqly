package io.souqly.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    /** Just the flag, so the per-request check does not load the whole account. */
    @Query("SELECT u.enabled FROM User u WHERE u.id = :id")
    Optional<Boolean> findEnabledById(@Param("id") Long id);
}
