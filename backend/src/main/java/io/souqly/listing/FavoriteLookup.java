package io.souqly.listing;

/**
 * The one thing the listing module needs to know about favourites.
 *
 * <p>A narrow interface rather than a dependency on the favourite module's repository: the
 * listing module states what it needs, and the favourite module provides it. That keeps the
 * module boundary real instead of decorative.
 */
public interface FavoriteLookup {

    boolean isFavorited(Long userId, Long listingId);
}
