package io.souqly.favorite;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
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

    /**
     * Saves the pair unless it is already saved, in one statement.
     *
     * <p>A check followed by an insert races: two requests both see "not saved", both insert,
     * and the loser fails at commit with a constraint violation. {@code ON CONFLICT DO NOTHING}
     * lets the primary key decide instead, and the row count says whether this call was the one
     * that saved it.
     *
     * @return 1 when the row was inserted, 0 when it already existed
     */
    @Modifying
    @Query(value = """
            INSERT INTO favorites (user_id, listing_id, created_at)
            VALUES (:userId, :listingId, NOW())
            ON CONFLICT (user_id, listing_id) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("userId") Long userId, @Param("listingId") Long listingId);

    /** @return 1 when a row was deleted, 0 when there was nothing to delete */
    @Modifying
    @Query("DELETE FROM Favorite f WHERE f.id.userId = :userId AND f.id.listingId = :listingId")
    int deletePair(@Param("userId") Long userId, @Param("listingId") Long listingId);
}
