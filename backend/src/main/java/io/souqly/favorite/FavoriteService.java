package io.souqly.favorite;

import io.souqly.listing.FavoriteLookup;
import io.souqly.listing.Listing;
import io.souqly.listing.ListingRepository;
import io.souqly.listing.dto.ListingSummary;
import io.souqly.shared.error.ConflictException;
import io.souqly.shared.error.NotFoundException;
import io.souqly.shared.web.PageResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

@Service
public class FavoriteService implements FavoriteLookup {

    private static final Logger log = LoggerFactory.getLogger(FavoriteService.class);

    private final FavoriteRepository favorites;
    private final ListingRepository listings;

    public FavoriteService(FavoriteRepository favorites, ListingRepository listings) {
        this.favorites = favorites;
        this.listings = listings;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isFavorited(Long userId, Long listingId) {
        if (userId == null || listingId == null) {
            return false;
        }
        return favorites.existsById(new FavoriteId(userId, listingId));
    }

    /**
     * Saves a listing for later.
     *
     * <p>Idempotent on purpose: tapping the heart twice, or two tabs doing it at once, must not
     * produce two rows or a counter that drifts. The insert lets the primary key settle a race,
     * and the counter moves only when this call is the one that inserted the row. Both are
     * single statements, so neither the counter nor the advert's version is read-modify-write.
     */
    @Transactional
    public void add(Long userId, String reference) {
        Listing listing = requireListing(reference);

        if (!listing.isPubliclyVisible()) {
            throw new ConflictException("LISTING_NOT_AVAILABLE",
                    "This listing is no longer available");
        }
        if (listing.isOwnedBy(userId)) {
            throw new ConflictException("OWN_LISTING", "You cannot save your own listing");
        }

        if (favorites.insertIfAbsent(userId, listing.getId()) == 1) {
            listings.adjustFavoriteCount(listing.getId(), 1);
        } else {
            log.debug("Favourite already existed for user {} listing {}", userId, listing.getId());
        }
    }

    @Transactional
    public void remove(Long userId, String reference) {
        Listing listing = requireListing(reference);

        if (favorites.deletePair(userId, listing.getId()) == 1) {
            listings.adjustFavoriteCount(listing.getId(), -1);
        }
    }

    /**
     * The user's saved listings.
     *
     * <p>Two queries rather than a join: one page of ids, then one fetch of those listings with
     * their images. A join with a collection fetch cannot be paginated in the database — Hibernate
     * would read every row and paginate in memory.
     */
    @Transactional(readOnly = true)
    public PageResponse<ListingSummary> list(Long userId, Pageable pageable) {
        Page<Long> ids = favorites.findListingIdsByUser(userId, pageable);
        if (ids.isEmpty()) {
            return new PageResponse<>(List.of(), ids.getNumber(), ids.getSize(),
                    ids.getTotalElements(), ids.getTotalPages(), ids.hasNext());
        }

        Map<Long, Listing> byId = listings.findAllByIdIn(ids.getContent()).stream()
                .collect(java.util.stream.Collectors.toMap(Listing::getId, Function.identity()));

        // findAllByIdIn does not preserve the ids' order, so the page order is restored here.
        List<ListingSummary> items = ids.getContent().stream()
                .map(byId::get)
                .filter(java.util.Objects::nonNull)
                .map(ListingSummary::from)
                .toList();

        return new PageResponse<>(items, ids.getNumber(), ids.getSize(),
                ids.getTotalElements(), ids.getTotalPages(), ids.hasNext());
    }

    /**
     * Recomputes a listing's favourite counter from the rows themselves.
     *
     * <p>A denormalised counter can drift — a row deleted by a cascade, a bug, a manual fix — so
     * there is a way to put it right that does not involve editing the database by hand.
     */
    @Transactional
    public int reconcileCount(String reference) {
        Listing listing = requireListing(reference);
        long actual = favorites.countByIdListingId(listing.getId());
        listing.adjustFavoriteCount((int) actual - listing.getFavoriteCount());
        return listing.getFavoriteCount();
    }

    private Listing requireListing(String reference) {
        return listings.findByReference(reference)
                .orElseThrow(() -> new NotFoundException("LISTING_NOT_FOUND",
                        "No listing with reference " + reference));
    }
}
