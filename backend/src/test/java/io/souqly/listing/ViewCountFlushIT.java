package io.souqly.listing;

import io.souqly.support.ImageFixtures;
import io.souqly.support.IntegrationTest;
import io.souqly.support.ListingFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Views are buffered in Redis and flushed in batches, so this covers the whole path: a request
 * increments a counter outside the database, and the job moves it in.
 */
class ViewCountFlushIT extends IntegrationTest {

    @Autowired
    private ListingMaintenanceJobs jobs;

    @Autowired
    private ListingRepository listings;

    @Autowired
    private ViewCounter viewCounter;

    private String sellerToken;
    private String reference;

    @BeforeEach
    void seed() throws Exception {
        sellerToken = registerAndGetToken("seller@example.com", "Seller");
        // Clear anything a previous test left in the buffer.
        viewCounter.drain();

        MvcResult created = mockMvc.perform(post("/api/listings")
                        .header("Authorization", bearer(sellerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ListingFixtures.car("Honda Civic 2019",
                                "A clean car with one owner and full service history throughout.",
                                "850000")))
                .andExpect(status().isCreated())
                .andReturn();

        reference = objectMapper.readTree(created.getResponse().getContentAsString())
                .get("reference").asText();

        mockMvc.perform(multipart("/api/listings/" + reference + "/images")
                        .file(ImageFixtures.jpeg("car.jpg"))
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(status().isCreated());
        mockMvc.perform(patch("/api/listings/" + reference + "/publish")
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("views are not written to the database until the job runs")
    void viewsAreBufferedThenFlushed() throws Exception {
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(get("/api/listings/" + reference)).andExpect(status().isOk());
        }

        assertThat(listings.findByReference(reference).orElseThrow().getViewCount())
                .as("the hot row must not be touched on every view")
                .isZero();

        jobs.flushNow();

        assertThat(listings.findByReference(reference).orElseThrow().getViewCount())
                .isEqualTo(5);
    }

    @Test
    @DisplayName("draining twice does not count the same views again")
    void flushIsNotDoubleCounted() throws Exception {
        mockMvc.perform(get("/api/listings/" + reference)).andExpect(status().isOk());

        jobs.flushNow();
        jobs.flushNow();

        assertThat(listings.findByReference(reference).orElseThrow().getViewCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("the seller looking at their own listing does not inflate its count")
    void ownerViewsDoNotCount() throws Exception {
        mockMvc.perform(get("/api/listings/" + reference)
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(status().isOk());

        jobs.flushNow();

        assertThat(listings.findByReference(reference).orElseThrow().getViewCount()).isZero();
    }

    @Test
    @DisplayName("the expiry job retires a listing whose expiry has passed")
    void expiryJobRetiresOverdueListings() {
        Listing listing = listings.findByReference(reference).orElseThrow();
        assertThat(listing.getStatus()).isEqualTo(ListingStatus.ACTIVE);

        // Jump the clock forward by expiring everything due within the next 31 days.
        int expired = jobs.expireDueBy(
                java.time.Instant.now().plus(java.time.Duration.ofDays(31)));

        assertThat(expired).isEqualTo(1);
        assertThat(listings.findByReference(reference).orElseThrow().getStatus())
                .isEqualTo(ListingStatus.EXPIRED);
    }
}
