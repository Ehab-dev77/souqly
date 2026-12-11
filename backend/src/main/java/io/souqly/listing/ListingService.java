package io.souqly.listing;

import io.souqly.auth.User;
import io.souqly.auth.UserRepository;
import io.souqly.catalog.Category;
import io.souqly.catalog.CategoryService;
import io.souqly.listing.dto.CreateListingRequest;
import io.souqly.listing.dto.ListingDetail;
import io.souqly.listing.dto.ListingSummary;
import io.souqly.listing.dto.UpdateListingRequest;
import io.souqly.listing.search.ListingSearchQuery;
import io.souqly.listing.search.ListingSpecifications;
import io.souqly.shared.error.ConflictException;
import io.souqly.shared.error.ForbiddenException;
import io.souqly.shared.error.NotFoundException;
import io.souqly.shared.security.AuthenticatedUser;
import io.souqly.shared.web.PageResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
public class ListingService {

    private static final Logger log = LoggerFactory.getLogger(ListingService.class);

    /** Adverts one account may post in a rolling 24 hours. Cheap, effective spam control. */
    static final int DAILY_POSTING_LIMIT = 10;

    private final ListingRepository listings;
    private final UserRepository users;
    private final CategoryService categories;
    private final ReferenceGenerator references;
    private final FavoriteLookup favorites;
    private final ViewCounter viewCounter;
    private final Clock clock;

    public ListingService(ListingRepository listings,
                          UserRepository users,
                          CategoryService categories,
                          ReferenceGenerator references,
                          FavoriteLookup favorites,
                          ViewCounter viewCounter,
                          Clock clock) {
        this.listings = listings;
        this.users = users;
        this.categories = categories;
        this.references = references;
        this.favorites = favorites;
        this.viewCounter = viewCounter;
        this.clock = clock;
    }

    /** The public search. Only ACTIVE adverts, however the query is shaped. */
    @Transactional(readOnly = true)
    public PageResponse<ListingSummary> search(ListingSearchQuery query, Pageable pageable) {
        ListingSearchQuery publicQuery = new ListingSearchQuery(
                query.keyword(), query.categoryIds(), query.governorate(), query.condition(),
                query.minPrice(), query.maxPrice(), query.negotiableOnly(), query.sellerId(),
                List.of(ListingStatus.ACTIVE), query.sort());

        Page<Listing> page = listings.findAll(ListingSpecifications.matching(publicQuery),
                unsorted(pageable));

        return PageResponse.from(page, ListingSummary::from);
    }

    /**
     * One advert by its public reference.
     *
     * <p>A draft, expired or removed advert is visible only to its owner and to administrators,
     * so a stale link from a search engine does not show a withdrawn advert to the world.
     */
    @Transactional(readOnly = true)
    public ListingDetail findByReference(String reference, AuthenticatedUser viewer) {
        Listing listing = require(reference);

        boolean viewerMaySee = listing.isPubliclyVisible()
                || (viewer != null && viewer.canManage(listing.getSeller().getId()));
        if (!viewerMaySee) {
            throw new NotFoundException("LISTING_NOT_FOUND", "No listing with reference " + reference);
        }

        Long viewerId = viewer == null ? null : viewer.id();

        // A seller refreshing their own advert should not inflate its view count.
        if (listing.isPubliclyVisible() && !listing.isOwnedBy(viewerId)) {
            viewCounter.recordView(listing.getId());
        }

        boolean favorited = viewerId != null && favorites.isFavorited(viewerId, listing.getId());
        return ListingDetail.from(listing, favorited, viewerId);
    }

    @Transactional
    public ListingDetail create(Long sellerId, CreateListingRequest request) {
        enforceDailyLimit(sellerId);

        User seller = users.findById(sellerId)
                .orElseThrow(() -> new NotFoundException("USER_NOT_FOUND", "Account not found"));
        Category category = requireLeafCategory(request.categorySlug());

        Listing listing = Listing.draft(
                uniqueReference(),
                seller,
                category,
                request.title().trim(),
                request.description().trim(),
                request.price(),
                request.negotiable(),
                request.condition(),
                request.governorate(),
                blankToNull(request.area()));

        Listing saved = listings.save(listing);
        log.info("Created listing {} for seller {}", saved.getReference(), sellerId);
        return ListingDetail.from(saved, false, sellerId);
    }

    @Transactional
    public ListingDetail update(String reference, AuthenticatedUser actor,
                                UpdateListingRequest request) {
        Listing listing = requireManageable(reference, actor);

        listing.edit(
                requireLeafCategory(request.categorySlug()),
                request.title().trim(),
                request.description().trim(),
                request.price(),
                request.negotiable(),
                request.condition(),
                request.governorate(),
                blankToNull(request.area()));

        return ListingDetail.from(listing, false, actor.id());
    }

    /** Makes a draft, or a renewed expired advert, visible. */
    @Transactional
    public ListingDetail publish(String reference, AuthenticatedUser actor) {
        Listing listing = requireManageable(reference, actor);

        if (listing.getImages().isEmpty()) {
            // An advert with no photograph gets almost no interest; refusing to publish one is
            // kinder to the seller than letting it sit unseen for thirty days.
            throw new ConflictException("NO_IMAGES",
                    "Add at least one photo before publishing this listing");
        }
        if (listing.getStatus() == ListingStatus.EXPIRED) {
            listing.renew();
        } else {
            listing.publish();
        }
        log.info("Published listing {}", reference);
        return ListingDetail.from(listing, false, actor.id());
    }

    @Transactional
    public ListingDetail markSold(String reference, AuthenticatedUser actor) {
        Listing listing = requireManageable(reference, actor);
        listing.markSold();
        return ListingDetail.from(listing, false, actor.id());
    }

    @Transactional
    public void remove(String reference, AuthenticatedUser actor) {
        Listing listing = requireManageable(reference, actor);
        listing.remove();
        log.info("Removed listing {} by user {}", reference, actor.id());
    }

    /** The seller's own adverts, in every state, newest first. */
    @Transactional(readOnly = true)
    public PageResponse<ListingSummary> mine(Long sellerId, Pageable pageable) {
        return PageResponse.from(
                listings.findBySellerIdOrderByCreatedAtDesc(sellerId, pageable),
                ListingSummary::from);
    }

    @Transactional(readOnly = true)
    public Listing require(String reference) {
        return listings.findByReference(reference)
                .orElseThrow(() -> new NotFoundException("LISTING_NOT_FOUND",
                        "No listing with reference " + reference));
    }

    /** Loads an advert and checks the caller may change it. Used by the media endpoints too. */
    @Transactional
    public Listing requireManageable(String reference, AuthenticatedUser actor) {
        Listing listing = require(reference);
        if (!actor.canManage(listing.getSeller().getId())) {
            throw new ForbiddenException("NOT_YOUR_LISTING", "This listing belongs to someone else");
        }
        return listing;
    }

    private void enforceDailyLimit(Long sellerId) {
        Instant since = clock.instant().minus(Duration.ofDays(1));
        long posted = listings.countBySellerSince(sellerId, since);
        if (posted >= DAILY_POSTING_LIMIT) {
            throw new ConflictException("DAILY_LIMIT_REACHED",
                    "You have reached the limit of %d listings per day".formatted(DAILY_POSTING_LIMIT));
        }
    }

    /**
     * Adverts are filed under a leaf category: "Vehicles" is a browse heading, "Cars" is where
     * an advert actually belongs. Allowing a top-level category would leave listings that no
     * sub-category filter can find.
     */
    private Category requireLeafCategory(String slug) {
        Category category = categories.requireBySlug(slug);
        if (category.isTopLevel()) {
            throw new ConflictException("CATEGORY_NOT_A_LEAF",
                    "Choose a specific sub-category, not the top-level \"%s\""
                            .formatted(category.getNameEn()));
        }
        return category;
    }

    private String uniqueReference() {
        for (int attempt = 0; attempt < 5; attempt++) {
            String candidate = references.next();
            if (!listings.existsByReference(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not generate a unique listing reference");
    }

    /**
     * Ordering comes from the specification, not from the page request, because relevance is
     * computed rather than stored. A sort arriving on the pageable would silently override it.
     */
    private Pageable unsorted(Pageable pageable) {
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
