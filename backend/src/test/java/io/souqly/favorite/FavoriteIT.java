package io.souqly.favorite;

import io.souqly.support.ImageFixtures;
import io.souqly.support.IntegrationTest;
import io.souqly.support.ListingFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class FavoriteIT extends IntegrationTest {

    private String sellerToken;
    private String buyerToken;
    private String reference;

    @BeforeEach
    void seed() throws Exception {
        sellerToken = registerAndGetToken("seller@example.com", "Seller");
        buyerToken = registerAndGetToken("buyer@example.com", "Buyer");

        MvcResult created = mockMvc.perform(post("/api/listings")
                        .header("Authorization", bearer(sellerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ListingFixtures.laptop("Dell Latitude 5420",
                                "Business laptop in very good condition, sixteen gigabytes of memory.",
                                "32000")))
                .andExpect(status().isCreated())
                .andReturn();

        reference = objectMapper.readTree(created.getResponse().getContentAsString())
                .get("reference").asText();

        mockMvc.perform(multipart("/api/listings/" + reference + "/images")
                        .file(ImageFixtures.jpeg("laptop.jpg"))
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(status().isCreated());
        mockMvc.perform(patch("/api/listings/" + reference + "/publish")
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("saving a listing twice counts once")
    void savingIsIdempotent() throws Exception {
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(put("/api/favorites/" + reference)
                            .header("Authorization", bearer(buyerToken)))
                    .andExpect(status().isNoContent());
        }

        mockMvc.perform(get("/api/favorites").header("Authorization", bearer(buyerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1));

        mockMvc.perform(get("/api/listings/" + reference))
                .andExpect(jsonPath("$.favoriteCount").value(1));
    }

    @Test
    @DisplayName("the detail page tells each viewer whether they saved it")
    void favoritedFlagIsPerViewer() throws Exception {
        mockMvc.perform(put("/api/favorites/" + reference)
                        .header("Authorization", bearer(buyerToken)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/listings/" + reference)
                        .header("Authorization", bearer(buyerToken)))
                .andExpect(jsonPath("$.favoritedByMe").value(true));

        mockMvc.perform(get("/api/listings/" + reference))
                .andExpect(jsonPath("$.favoritedByMe").value(false));
    }

    @Test
    @DisplayName("removing a save decrements the counter and never goes negative")
    void removingSave() throws Exception {
        mockMvc.perform(put("/api/favorites/" + reference)
                        .header("Authorization", bearer(buyerToken)))
                .andExpect(status().isNoContent());

        mockMvc.perform(delete("/api/favorites/" + reference)
                        .header("Authorization", bearer(buyerToken)))
                .andExpect(status().isNoContent());
        // A second delete must be harmless.
        mockMvc.perform(delete("/api/favorites/" + reference)
                        .header("Authorization", bearer(buyerToken)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/listings/" + reference))
                .andExpect(jsonPath("$.favoriteCount").value(0));
    }

    @Test
    @DisplayName("you cannot save your own listing")
    void cannotSaveOwnListing() throws Exception {
        mockMvc.perform(put("/api/favorites/" + reference)
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("OWN_LISTING"));
    }

    @Test
    @DisplayName("saving requires signing in")
    void savingRequiresAuth() throws Exception {
        mockMvc.perform(put("/api/favorites/" + reference))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("saving a listing that does not exist is a 404")
    void unknownListing() throws Exception {
        mockMvc.perform(put("/api/favorites/SQ-000000-ZZZZZZ")
                        .header("Authorization", bearer(buyerToken)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("LISTING_NOT_FOUND"));
    }

    @Test
    @DisplayName("a withdrawn listing can no longer be saved")
    void cannotSaveWithdrawnListing() throws Exception {
        mockMvc.perform(delete("/api/listings/" + reference)
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(status().isNoContent());

        mockMvc.perform(put("/api/favorites/" + reference)
                        .header("Authorization", bearer(buyerToken)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("LISTING_NOT_AVAILABLE"));
    }
}
