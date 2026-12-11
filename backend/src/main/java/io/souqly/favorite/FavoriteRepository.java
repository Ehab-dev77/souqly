package io.souqly.favorite;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FavoriteRepository extends JpaRepository<Favorite, FavoriteId> {

    boolean existsById(FavoriteId id);

    /** The listing ids this user saved, newest first — the service then loads the listings. */
    @Query("""
            SELECT f.id.listingId FROM Favorite f
             WHERE f.id.userId = :userId
             ORDER BY f.createdAt DESC
            """)
    Page<Long> findListingIdsByUser(@Param("userId") Long userId, Pageable pageable);

    long countByIdListingId(Long listingId);
}
