package io.souqly.listing;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Map;

/**
 * The two background jobs the listing module needs.
 *
 * <p>Both are written so that running them twice, or not at all for an hour, changes nothing
 * except freshness: expiry is driven by a timestamp comparison, and the view flush drains a
 * buffer that refills on its own.
 */
@Component
public class ListingMaintenanceJobs {

    private static final Logger log = LoggerFactory.getLogger(ListingMaintenanceJobs.class);

    private final ListingRepository listings;
    private final ViewCounter viewCounter;
    private final Clock clock;

    public ListingMaintenanceJobs(ListingRepository listings, ViewCounter viewCounter, Clock clock) {
        this.listings = listings;
        this.viewCounter = viewCounter;
        this.clock = clock;
    }

    /** Retires adverts past their thirty days. */
    @Scheduled(fixedDelayString = "${souqly.jobs.expiry-interval:PT10M}")
    @Transactional
    public void expireOverdueListings() {
        int expired = expireNow();
        if (expired > 0) {
            log.info("Expired {} listing(s)", expired);
        }
    }

    /** Separated from the schedule so a test can run it without waiting. */
    @Transactional
    public int expireNow() {
        return expireDueBy(clock.instant());
    }

    /**
     * Retires everything due by {@code cutoff}.
     *
     * <p>Takes the cutoff as an argument so a test can move the clock forward instead of waiting
     * thirty days, and so the transaction the bulk update needs is always present — calling the
     * repository method directly from outside a transaction fails on the automatic flush.
     */
    @Transactional
    public int expireDueBy(java.time.Instant cutoff) {
        return listings.expireListingsDueBy(cutoff);
    }

    /** Moves buffered view counts into the database. */
    @Scheduled(fixedDelayString = "${souqly.jobs.view-flush-interval:PT1M}")
    @Transactional
    public void flushViewCounts() {
        int updated = flushNow();
        if (updated > 0) {
            log.debug("Flushed view counts for {} listing(s)", updated);
        }
    }

    @Transactional
    public int flushNow() {
        Map<Long, Long> drained = viewCounter.drain();
        int updated = 0;
        for (Map.Entry<Long, Long> entry : drained.entrySet()) {
            // A listing deleted between the view and the flush updates no rows; that is fine.
            updated += listings.addViews(entry.getKey(), entry.getValue());
        }
        return updated;
    }
}
