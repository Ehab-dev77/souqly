package io.souqly.listing.search;

import io.souqly.listing.Listing;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds the search query: optional filters plus full-text matching plus ordering, all in one
 * type-safe {@code Specification} that Spring Data can also count for pagination.
 */
public final class ListingSpecifications {

    private ListingSpecifications() {
    }

    public static Specification<Listing> matching(ListingSearchQuery query) {
        return (root, criteriaQuery, builder) -> {
            List<Predicate> predicates = new ArrayList<>();

            predicates.add(root.get("status").in(query.statuses()));

            if (!query.categoryIds().isEmpty()) {
                predicates.add(root.get("category").get("id").in(query.categoryIds()));
            }
            if (query.governorate() != null) {
                predicates.add(builder.equal(root.get("governorate"), query.governorate()));
            }
            if (query.condition() != null) {
                predicates.add(builder.equal(root.get("condition"), query.condition()));
            }
            if (query.minPrice() != null) {
                predicates.add(builder.greaterThanOrEqualTo(root.get("price"), query.minPrice()));
            }
            if (query.maxPrice() != null) {
                predicates.add(builder.lessThanOrEqualTo(root.get("price"), query.maxPrice()));
            }
            if (Boolean.TRUE.equals(query.negotiableOnly())) {
                predicates.add(builder.isTrue(root.get("negotiable")));
            }
            if (query.sellerId() != null) {
                predicates.add(builder.equal(root.get("seller").get("id"), query.sellerId()));
            }
            if (query.hasKeyword()) {
                predicates.add(builder.isTrue(matchesKeyword(root, builder, query.keyword())));
            }

            applyOrdering(root, criteriaQuery, builder, query);

            return builder.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static Expression<Boolean> matchesKeyword(Root<Listing> root,
                                                      CriteriaBuilder builder,
                                                      String keyword) {
        // Both arguments are bound as parameters by the Criteria API, so the keyword is never
        // concatenated into SQL however strange its contents.
        return builder.function(
                PostgresFullTextFunctions.MATCHES,
                Boolean.class,
                root.get("searchVector"),
                builder.literal(keyword));
    }

    private static Expression<Float> rank(Root<Listing> root,
                                          CriteriaBuilder builder,
                                          String keyword) {
        return builder.function(
                PostgresFullTextFunctions.RANK,
                Float.class,
                root.get("searchVector"),
                builder.literal(keyword));
    }

    /**
     * Ordering is applied here rather than through {@code Pageable} because relevance is a
     * function of the row, not a column, and {@code Sort} cannot express that.
     *
     * <p>The guard matters: Spring Data runs the same specification again as a {@code count}
     * query, and PostgreSQL rejects an ORDER BY on a column that is not in a count's select
     * list. So ordering is skipped whenever the query being built returns a number.
     */
    private static void applyOrdering(Root<Listing> root,
                                      CriteriaQuery<?> criteriaQuery,
                                      CriteriaBuilder builder,
                                      ListingSearchQuery query) {
        Class<?> resultType = criteriaQuery.getResultType();
        if (resultType == Long.class || resultType == long.class) {
            return;
        }

        List<Order> orders = new ArrayList<>();
        switch (query.effectiveSort()) {
            case RELEVANCE -> {
                orders.add(builder.desc(rank(root, builder, query.keyword())));
                orders.add(builder.desc(root.get("publishedAt")));
            }
            case PRICE_ASC -> orders.add(builder.asc(root.get("price")));
            case PRICE_DESC -> orders.add(builder.desc(root.get("price")));
            case MOST_VIEWED -> orders.add(builder.desc(root.get("viewCount")));
            case NEWEST -> orders.add(builder.desc(root.get("publishedAt")));
        }
        // A deterministic tie-breaker: without it two adverts of the same price can swap places
        // between pages and the user sees one twice and never sees the other.
        orders.add(builder.desc(root.get("id")));

        criteriaQuery.orderBy(orders);
    }
}
