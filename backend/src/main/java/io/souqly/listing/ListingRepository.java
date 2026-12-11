package io.souqly.listing;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ListingRepository
        extends JpaRepository<Listing, Long>, JpaSpecificationExecutor<Listing> {

    /**
     * Loads one advert with everything the detail page shows, in a single query. Without the
     * graph this is four extra selects: seller, category, images, and the category's parent.
     */
    @EntityGraph(attributePaths = {"seller", "category", "images"})
    Optional<Listing> findByReference(String reference);

    boolean existsByReference(String reference);

    @EntityGraph(attributePaths = {"seller", "category", "images"})
    Page<Listing> findBySellerIdOrderByCreatedAtDesc(Long sellerId, Pageable pageable);

    /** How many adverts this seller posted since the given moment — the daily posting limit. */
    @Query("SELECT COUNT(l) FROM Listing l WHERE l.seller.id = :sellerId AND l.createdAt >= :since")
    long countBySellerSince(@Param("sellerId") Long sellerId, @Param("since") Instant since);

    /**
     * Retires adverts whose time is up, in one statement rather than loading each one.
     *
     * @return how many were expired
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Listing l
               SET l.status = io.souqly.listing.ListingStatus.EXPIRED,
                   l.updatedAt = :now
             WHERE l.status = io.souqly.listing.ListingStatus.ACTIVE
               AND l.expiresAt IS NOT NULL
               AND l.expiresAt <= :now
            """)
    int expireListingsDueBy(@Param("now") Instant now);

    /**
     * Adds a batch of buffered views to a row.
     *
     * <p>A plain UPDATE rather than a read-modify-write: the increment happens inside the
     * database so two concurrent flushes cannot lose each other's counts, and it deliberately
     * does not touch {@code version} or {@code updated_at} — a view is not an edit.
     */
    @Modifying
    @Query(value = "UPDATE listings SET view_count = view_count + :delta WHERE id = :id",
            nativeQuery = true)
    int addViews(@Param("id") Long id, @Param("delta") long delta);

    /**
     * Moves the favourite counter by {@code delta} inside the database, never below zero.
     *
     * <p>For the same reason as {@link #addViews}: loading the advert, changing the field and
     * saving it bumps {@code version}, so two people saving the same advert at once had one of
     * them rejected as a concurrent edit. A save is not an edit, so this leaves {@code version}
     * and {@code updated_at} alone.
     */
    @Modifying
    @Query(value = """
            UPDATE listings
               SET favorite_count = GREATEST(0, favorite_count + :delta)
             WHERE id = :id
            """, nativeQuery = true)
    int adjustFavoriteCount(@Param("id") Long id, @Param("delta") int delta);

    @Query("SELECT l.id FROM Listing l WHERE l.reference = :reference")
    Optional<Long> findIdByReference(@Param("reference") String reference);

    @EntityGraph(attributePaths = {"seller", "category", "images"})
    List<Listing> findAllByIdIn(List<Long> ids);
}
