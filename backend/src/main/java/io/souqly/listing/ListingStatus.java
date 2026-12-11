package io.souqly.listing;

import java.util.Set;

/**
 * The life of an advert.
 *
 * <pre>
 *   DRAFT ──publish──▶ ACTIVE ──┬──▶ SOLD
 *                               ├──▶ EXPIRED   (after 30 days, by the scheduled job)
 *                               └──▶ REMOVED   (by the seller or an administrator)
 * </pre>
 *
 * An expired advert can be renewed, which is the one transition that goes backwards.
 */
public enum ListingStatus {

    DRAFT,
    ACTIVE,
    SOLD,
    EXPIRED,
    REMOVED;

    public Set<ListingStatus> allowedNext() {
        return switch (this) {
            case DRAFT -> Set.of(ACTIVE, REMOVED);
            case ACTIVE -> Set.of(SOLD, EXPIRED, REMOVED);
            case EXPIRED -> Set.of(ACTIVE, REMOVED);
            case SOLD -> Set.of(REMOVED);
            case REMOVED -> Set.of();
        };
    }

    public boolean canTransitionTo(ListingStatus next) {
        return allowedNext().contains(next);
    }

    /** @return true once no further transition is possible. */
    public boolean isTerminal() {
        return allowedNext().isEmpty();
    }

    /** Only an ACTIVE advert appears in search results. */
    public boolean isPubliclyVisible() {
        return this == ACTIVE;
    }
}
