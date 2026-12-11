package io.souqly.listing;

import io.souqly.shared.error.ConflictException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The advert's own rules, tested without Spring or a database. */
class ListingTest {

    private Listing draft() {
        return Listing.draft("SQ-261212-ABC234", null, null, "Honda Civic 2019",
                "Well kept, one owner, full service history.", new BigDecimal("850000.00"),
                true, ItemCondition.USED_GOOD, Governorate.ALEXANDRIA, "Smouha");
    }

    @Test
    @DisplayName("a new advert is a draft and is not publicly visible")
    void startsAsDraft() {
        Listing listing = draft();

        assertThat(listing.getStatus()).isEqualTo(ListingStatus.DRAFT);
        assertThat(listing.isPubliclyVisible()).isFalse();
        assertThat(listing.getPublishedAt()).isNull();
        assertThat(listing.getExpiresAt()).isNull();
    }

    @Test
    @DisplayName("publishing makes it visible and sets the thirty-day clock")
    void publishingSetsExpiry() {
        Listing listing = draft();

        listing.publish();

        assertThat(listing.getStatus()).isEqualTo(ListingStatus.ACTIVE);
        assertThat(listing.isPubliclyVisible()).isTrue();
        assertThat(listing.getPublishedAt()).isNotNull();
        assertThat(listing.getExpiresAt())
                .isCloseTo(listing.getPublishedAt().plus(Listing.ACTIVE_PERIOD),
                        org.assertj.core.api.Assertions.within(5, java.time.temporal.ChronoUnit.SECONDS));
    }

    @Test
    @DisplayName("a removed advert cannot come back")
    void removedIsTerminal() {
        Listing listing = draft();
        listing.remove();

        assertThat(listing.getStatus().isTerminal()).isTrue();
        assertThatThrownBy(listing::publish)
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("cannot move from REMOVED");
    }

    @Test
    @DisplayName("a sold advert can no longer be edited")
    void soldCannotBeEdited() {
        Listing listing = draft();
        listing.publish();
        listing.markSold();

        assertThatThrownBy(() -> listing.edit(null, "New title", "A new description that is long enough",
                new BigDecimal("1.00"), false, ItemCondition.NEW, Governorate.CAIRO, null))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("no longer be edited");
    }

    @Test
    @DisplayName("only an expired advert can be renewed, and renewal resets the clock")
    void renewalRequiresExpiry() {
        Listing listing = draft();
        listing.publish();

        assertThatThrownBy(listing::renew)
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Only an expired listing");

        listing.expire();
        java.time.Instant firstExpiry = listing.getExpiresAt();

        listing.renew();

        assertThat(listing.getStatus()).isEqualTo(ListingStatus.ACTIVE);
        assertThat(listing.getExpiresAt()).isAfterOrEqualTo(firstExpiry);
    }

    @Test
    @DisplayName("publishing an advert twice is harmless")
    void publishIsIdempotent() {
        Listing listing = draft();
        listing.publish();
        java.time.Instant firstPublished = listing.getPublishedAt();

        listing.publish();

        assertThat(listing.getStatus()).isEqualTo(ListingStatus.ACTIVE);
        assertThat(listing.getPublishedAt())
                .as("the original publication date must not be rewritten")
                .isEqualTo(firstPublished);
    }

    @Test
    @DisplayName("images are numbered from zero and capped")
    void imagesArePositionedAndCapped() {
        Listing listing = draft();

        for (int i = 0; i < Listing.MAX_IMAGES; i++) {
            listing.addImage("key" + i, "thumb" + i, "image/jpeg", 1000, 800, 600);
        }

        assertThat(listing.getImages()).hasSize(Listing.MAX_IMAGES);
        assertThat(listing.getImages().get(0).getPosition()).isZero();
        assertThat(listing.getImages().get(Listing.MAX_IMAGES - 1).getPosition())
                .isEqualTo(Listing.MAX_IMAGES - 1);

        assertThatThrownBy(() -> listing.addImage("extra", "extraThumb", "image/jpeg", 1, 1, 1))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("at most");
    }

    @Test
    @DisplayName("the favourite counter never goes below zero")
    void favoriteCountNeverNegative() {
        Listing listing = draft();

        listing.adjustFavoriteCount(-5);

        assertThat(listing.getFavoriteCount()).isZero();
    }

    @Test
    @DisplayName("ownership is by seller id, and a null viewer owns nothing")
    void ownershipCheck() {
        Listing listing = draft();

        assertThat(listing.isOwnedBy(null)).isFalse();
    }
}
