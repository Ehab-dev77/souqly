package io.souqly.listing.search;

/** The orderings the search endpoint accepts. A closed set: no client-supplied SQL. */
public enum ListingSort {

    /** Best text match first. Falls back to NEWEST when there is no keyword to rank against. */
    RELEVANCE,

    NEWEST,
    PRICE_ASC,
    PRICE_DESC,
    MOST_VIEWED
}
