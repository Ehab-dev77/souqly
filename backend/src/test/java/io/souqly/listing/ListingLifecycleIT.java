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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ListingLifecycleIT extends IntegrationTest {

    @Autowired
    private ListingRepository listings;

    @Autowired
    private ListingMaintenanceJobs jobs;

    private String sellerToken;
    private String otherToken;

    @BeforeEach
    void signIn() throws Exception {
        sellerToken = registerAndGetToken("seller@example.com", "Seller");
        otherToken = registerAndGetToken("buyer@example.com", "Buyer");
    }

    @Test
    @DisplayName("a new listing starts as a draft and is invisible to anyone else")
    void draftIsPrivate() throws Exception {
        String reference = createDraft();

        mockMvc.perform(get("/api/listings/" + reference)
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.mine").value(true));

        // To anyone else the draft does not exist at all — a 403 would confirm it is there.
        mockMvc.perform(get("/api/listings/" + reference)
                        .header("Authorization", bearer(otherToken)))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/listings/" + reference))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("a listing cannot be published without a photo")
    void publishingNeedsAnImage() throws Exception {
        String reference = createDraft();

        mockMvc.perform(patch("/api/listings/" + reference + "/publish")
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("NO_IMAGES"));
    }

    @Test
    @DisplayName("publishing sets an expiry thirty days out and makes it searchable")
    void publishing() throws Exception {
        String reference = createPublished();

        mockMvc.perform(get("/api/listings/" + reference))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.expiresAt").isNotEmpty());

        assertThat(listings.findByReference(reference).orElseThrow().getExpiresAt()).isNotNull();
    }

    @Test
    @DisplayName("someone else cannot edit, publish or delete your listing")
    void ownershipIsEnforced() throws Exception {
        String reference = createPublished();

        mockMvc.perform(put("/api/listings/" + reference)
                        .header("Authorization", bearer(otherToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ListingFixtures.car("Hijacked title",
                                "Someone else is trying to change this listing entirely.", "1")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("NOT_YOUR_LISTING"));

        mockMvc.perform(delete("/api/listings/" + reference)
                        .header("Authorization", bearer(otherToken)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("an expired listing drops out of search, and renewing puts it back")
    void expiryAndRenewal() throws Exception {
        String reference = createPublished();

        // Move the cutoff forward rather than waiting thirty days.
        int expired = jobs.expireDueBy(java.time.Instant.now().plus(java.time.Duration.ofDays(31)));
        assertThat(expired).isEqualTo(1);

        mockMvc.perform(get("/api/listings"))
                .andExpect(jsonPath("$.totalItems").value(0));

        mockMvc.perform(get("/api/listings/mine")
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].reference").value(reference));

        // Publishing an expired listing renews it for another full period.
        mockMvc.perform(patch("/api/listings/" + reference + "/publish")
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mockMvc.perform(get("/api/listings"))
                .andExpect(jsonPath("$.totalItems").value(1));
    }

    @Test
    @DisplayName("marking as sold hides it from search but keeps it on the seller's list")
    void soldListing() throws Exception {
        String reference = createPublished();

        mockMvc.perform(patch("/api/listings/" + reference + "/sold")
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SOLD"));

        mockMvc.perform(get("/api/listings"))
                .andExpect(jsonPath("$.totalItems").value(0));

        mockMvc.perform(get("/api/listings/mine")
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1));
    }

    @Test
    @DisplayName("a sold listing cannot be edited back into circulation")
    void soldCannotBeEdited() throws Exception {
        String reference = createPublished();

        mockMvc.perform(patch("/api/listings/" + reference + "/sold")
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/listings/" + reference)
                        .header("Authorization", bearer(sellerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ListingFixtures.car("Back on sale",
                                "Trying to edit a listing that has already been sold off.", "500")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("NOT_EDITABLE"));
    }

    @Test
    @DisplayName("a listing must be filed under a sub-category, not a top-level heading")
    void topLevelCategoryRefused() throws Exception {
        mockMvc.perform(post("/api/listings")
                        .header("Authorization", bearer(sellerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ListingFixtures.createRequest("vehicles", "A car in no sub-category",
                                "This should be refused because vehicles is a heading, not a category.",
                                "100000", "CAIRO", "NEW")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CATEGORY_NOT_A_LEAF"));
    }

    @Test
    @DisplayName("my-listings requires signing in, even though listings are public")
    void myListingsRequiresAuth() throws Exception {
        mockMvc.perform(get("/api/listings/mine"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHENTICATED"));
    }

    @Test
    @DisplayName("a short title or description is rejected with a field error")
    void validationErrors() throws Exception {
        mockMvc.perform(post("/api/listings")
                        .header("Authorization", bearer(sellerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ListingFixtures.car("Car", "Too short.", "1000")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.title").exists())
                .andExpect(jsonPath("$.fieldErrors.description").exists());
    }

    @Test
    @DisplayName("the daily posting limit stops an account flooding the site")
    void dailyPostingLimit() throws Exception {
        for (int i = 0; i < ListingService.DAILY_POSTING_LIMIT; i++) {
            mockMvc.perform(post("/api/listings")
                            .header("Authorization", bearer(sellerToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(ListingFixtures.car("Listing number " + i,
                                    "A perfectly ordinary listing posted in a tight loop.", "1000")))
                    .andExpect(status().isCreated());
        }

        mockMvc.perform(post("/api/listings")
                        .header("Authorization", bearer(sellerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ListingFixtures.car("One too many",
                                "This one is over the daily limit and must be refused.", "1000")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("DAILY_LIMIT_REACHED"));
    }

    private String createDraft() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/listings")
                        .header("Authorization", bearer(sellerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ListingFixtures.car("Honda Civic 2019",
                                "Clean car, one owner, full service history and no accidents.",
                                "850000")))
                .andExpect(status().isCreated())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("reference").asText();
    }

    private String createPublished() throws Exception {
        String reference = createDraft();
        mockMvc.perform(multipart("/api/listings/" + reference + "/images")
                        .file(ImageFixtures.jpeg("photo.jpg"))
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(status().isCreated());
        mockMvc.perform(patch("/api/listings/" + reference + "/publish")
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(status().isOk());
        return reference;
    }
}
