package io.souqly.listing.dto;

import io.souqly.listing.Listing;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ListingDetail(
        String reference,
        String title,
        String description,
        BigDecimal price,
        String currency,
        boolean negotiable,
        String condition,
        String governorate,
        String area,
        String categorySlug,
        String status,
        List<Image> images,
        Seller seller,
        long viewCount,
        int favoriteCount,
        boolean favoritedByMe,
        boolean mine,
        Instant publishedAt,
        Instant expiresAt
) {

    public record Image(Long id, String url, String thumbnailUrl, int width, int height) {
    }

    /**
     * The seller as a buyer sees them. The phone number is included because a classifieds site
     * is useless without it, but the email never is: it is the sign-in credential.
     */
    public record Seller(String displayName, String phone, Instant memberSince) {
    }

    public static ListingDetail from(Listing listing, boolean favoritedByMe, Long viewerId) {
        return new ListingDetail(
                listing.getReference(),
                listing.getTitle(),
                listing.getDescription(),
                listing.getPrice(),
                listing.getCurrency(),
                listing.isNegotiable(),
                listing.getCondition().name(),
                listing.getGovernorate().name(),
                listing.getArea(),
                listing.getCategory().getSlug(),
                listing.getStatus().name(),
                listing.getImages().stream()
                        .map(image -> new Image(
                                image.getId(),
                                "/api/images/" + image.getStorageKey(),
                                "/api/images/" + image.getThumbKey(),
                                image.getWidth(),
                                image.getHeight()))
                        .toList(),
                new Seller(
                        listing.getSeller().getDisplayName(),
                        listing.getSeller().getPhone(),
                        listing.getSeller().getCreatedAt()),
                listing.getViewCount(),
                listing.getFavoriteCount(),
                favoritedByMe,
                listing.isOwnedBy(viewerId),
                listing.getPublishedAt(),
                listing.getExpiresAt());
    }
}
