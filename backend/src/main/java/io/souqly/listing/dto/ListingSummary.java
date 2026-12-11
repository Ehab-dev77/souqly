package io.souqly.listing.dto;

import io.souqly.listing.Listing;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * What a search result card shows. Deliberately smaller than {@link ListingDetail}: a results
 * page of fifty adverts has no need for descriptions or seller phone numbers.
 */
public record ListingSummary(
        String reference,
        String title,
        BigDecimal price,
        String currency,
        boolean negotiable,
        String condition,
        String governorate,
        String area,
        String categorySlug,
        String thumbnailUrl,
        int imageCount,
        long viewCount,
        int favoriteCount,
        Instant publishedAt
) {

    public static ListingSummary from(Listing listing) {
        return new ListingSummary(
                listing.getReference(),
                listing.getTitle(),
                listing.getPrice(),
                listing.getCurrency(),
                listing.isNegotiable(),
                listing.getCondition().name(),
                listing.getGovernorate().name(),
                listing.getArea(),
                listing.getCategory().getSlug(),
                listing.getImages().isEmpty()
                        ? null
                        : "/api/images/" + listing.getImages().get(0).getThumbKey(),
                listing.getImages().size(),
                listing.getViewCount(),
                listing.getFavoriteCount(),
                listing.getPublishedAt());
    }
}
