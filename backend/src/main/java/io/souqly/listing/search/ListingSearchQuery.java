package io.souqly.listing.search;

import io.souqly.listing.Governorate;
import io.souqly.listing.ItemCondition;
import io.souqly.listing.ListingStatus;

import java.math.BigDecimal;
import java.util.List;

/**
 * Everything the search can be narrowed by. Every field is optional; a query with all of them
 * empty is the plain "newest adverts" browse screen.
 *
 * @param categoryIds the category and its children, already expanded by the service
 * @param statuses    which states to include — the public search passes ACTIVE only
 */
public record ListingSearchQuery(
        String keyword,
        List<Long> categoryIds,
        Governorate governorate,
        ItemCondition condition,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        Boolean negotiableOnly,
        Long sellerId,
        List<ListingStatus> statuses,
        ListingSort sort
) {

    public ListingSearchQuery {
        keyword = keyword == null || keyword.isBlank() ? null : keyword.trim();
        categoryIds = categoryIds == null ? List.of() : List.copyOf(categoryIds);
        statuses = statuses == null || statuses.isEmpty()
                ? List.of(ListingStatus.ACTIVE)
                : List.copyOf(statuses);
        if (sort == null) {
            sort = keyword == null ? ListingSort.NEWEST : ListingSort.RELEVANCE;
        }
    }

    public boolean hasKeyword() {
        return keyword != null;
    }

    /** Ranking is meaningless without a keyword, so it degrades to newest-first. */
    public ListingSort effectiveSort() {
        return sort == ListingSort.RELEVANCE && !hasKeyword() ? ListingSort.NEWEST : sort;
    }
}
