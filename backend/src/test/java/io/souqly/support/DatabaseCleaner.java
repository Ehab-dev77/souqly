package io.souqly.support;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Empties the tables between tests.
 *
 * <p>Tests are not wrapped in a rolled-back transaction, because several of them assert on what
 * a scheduled job or a second request sees, and neither can see uncommitted rows. So the data is
 * cleared explicitly instead. Categories are left alone: they come from a migration, not a test.
 */
@Component
public class DatabaseCleaner {

    private final EntityManager entityManager;

    public DatabaseCleaner(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Transactional
    public void clean() {
        entityManager.createNativeQuery(
                "TRUNCATE TABLE favorites, listing_images, listings, users RESTART IDENTITY CASCADE")
                .executeUpdate();
    }
}
