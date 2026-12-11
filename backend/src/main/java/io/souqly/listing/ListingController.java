package io.souqly.listing;

import io.souqly.catalog.Category;
import io.souqly.catalog.CategoryService;
import io.souqly.listing.dto.CreateListingRequest;
import io.souqly.listing.dto.ListingDetail;
import io.souqly.listing.dto.ListingSummary;
import io.souqly.listing.dto.UpdateListingRequest;
import io.souqly.listing.search.ListingSearchQuery;
import io.souqly.listing.search.ListingSort;
import io.souqly.shared.error.BadRequestException;
import io.souqly.shared.security.AuthenticatedUser;
import io.souqly.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

@Tag(name = "Listings", description = "Search, post and manage adverts")
@RestController
@RequestMapping("/api/listings")
public class ListingController {

    private static final int MAX_PAGE_SIZE = 50;

    private final ListingService listingService;
    private final CategoryService categoryService;

    public ListingController(ListingService listingService, CategoryService categoryService) {
        this.listingService = listingService;
        this.categoryService = categoryService;
    }

    @Operation(summary = "Search active listings")
    @GetMapping
    public PageResponse<ListingSummary> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Governorate governorate,
            @RequestParam(required = false) ItemCondition condition,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) Boolean negotiableOnly,
            @RequestParam(required = false) ListingSort sort,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) int size) {

        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw new BadRequestException("INVALID_PRICE_RANGE",
                    "minPrice cannot be greater than maxPrice");
        }

        List<Long> categoryIds = List.of();
        if (category != null && !category.isBlank()) {
            Category resolved = categoryService.requireBySlug(category.trim());
            // Browsing a top-level category must include everything filed under its children.
            categoryIds = categoryService.idWithDescendants(resolved.getId());
        }

        ListingSearchQuery query = new ListingSearchQuery(
                q, categoryIds, governorate, condition, minPrice, maxPrice, negotiableOnly,
                null, List.of(ListingStatus.ACTIVE), sort);

        return listingService.search(query, PageRequest.of(page, Math.min(size, MAX_PAGE_SIZE)));
    }

    @Operation(summary = "One listing by its reference")
    @GetMapping("/{reference}")
    public ListingDetail getOne(@PathVariable String reference,
                                @AuthenticationPrincipal AuthenticatedUser viewer) {
        return listingService.findByReference(reference, viewer);
    }

    @Operation(summary = "Post a new listing as a draft")
    @PostMapping
    public ResponseEntity<ListingDetail> create(@AuthenticationPrincipal AuthenticatedUser user,
                                                @Valid @RequestBody CreateListingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(listingService.create(user.id(), request));
    }

    @Operation(summary = "Edit a listing you own")
    @PutMapping("/{reference}")
    public ListingDetail update(@PathVariable String reference,
                                @AuthenticationPrincipal AuthenticatedUser user,
                                @Valid @RequestBody UpdateListingRequest request) {
        return listingService.update(reference, user, request);
    }

    @Operation(summary = "Publish a draft, or renew an expired listing")
    @PatchMapping("/{reference}/publish")
    public ListingDetail publish(@PathVariable String reference,
                                 @AuthenticationPrincipal AuthenticatedUser user) {
        return listingService.publish(reference, user);
    }

    @Operation(summary = "Mark a listing as sold")
    @PatchMapping("/{reference}/sold")
    public ListingDetail markSold(@PathVariable String reference,
                                  @AuthenticationPrincipal AuthenticatedUser user) {
        return listingService.markSold(reference, user);
    }

    @Operation(summary = "Withdraw a listing")
    @DeleteMapping("/{reference}")
    public ResponseEntity<Void> remove(@PathVariable String reference,
                                       @AuthenticationPrincipal AuthenticatedUser user) {
        listingService.remove(reference, user);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Your own listings, in every state")
    @GetMapping("/mine")
    public PageResponse<ListingSummary> mine(@AuthenticationPrincipal AuthenticatedUser user,
                                             @RequestParam(defaultValue = "0") @Min(0) int page,
                                             @RequestParam(defaultValue = "20") @Min(1) int size) {
        return listingService.mine(user.id(), PageRequest.of(page, Math.min(size, MAX_PAGE_SIZE)));
    }
}
