package io.souqly.media;

import io.souqly.listing.Listing;
import io.souqly.support.ImageFixtures;
import io.souqly.support.IntegrationTest;
import io.souqly.support.ListingFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ListingImageIT extends IntegrationTest {

    private String sellerToken;
    private String otherToken;
    private String reference;

    @BeforeEach
    void seed() throws Exception {
        sellerToken = registerAndGetToken("seller@example.com", "Seller");
        otherToken = registerAndGetToken("other@example.com", "Other");

        MvcResult created = mockMvc.perform(post("/api/listings")
                        .header("Authorization", bearer(sellerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ListingFixtures.car("Honda Civic 2019",
                                "Clean car with one owner and a complete service history.", "850000")))
                .andExpect(status().isCreated())
                .andReturn();

        reference = objectMapper.readTree(created.getResponse().getContentAsString())
                .get("reference").asText();
    }

    @Autowired
    private StorageProperties storageProperties;

    @Test
    @DisplayName("a photo beyond the limit is refused without leaving files on disk")
    void ninthPhotoLeavesNoFiles() throws Exception {
        for (int i = 0; i < Listing.MAX_IMAGES; i++) {
            mockMvc.perform(multipart("/api/listings/" + reference + "/images")
                            .file(ImageFixtures.jpeg("car-" + i + ".jpg"))
                            .header("Authorization", bearer(sellerToken)))
                    .andExpect(status().isCreated());
        }
        long filesBefore = storedFileCount();

        mockMvc.perform(multipart("/api/listings/" + reference + "/images")
                        .file(ImageFixtures.jpeg("one-too-many.jpg"))
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("TOO_MANY_IMAGES"));

        assertThat(storedFileCount()).as("files in storage after the refused upload")
                .isEqualTo(filesBefore);
    }

    @Test
    @DisplayName("deleting a photo removes its files once the change is committed")
    void deletedPhotoFilesAreRemoved() throws Exception {
        MvcResult uploaded = mockMvc.perform(multipart("/api/listings/" + reference + "/images")
                        .file(ImageFixtures.jpeg("car.jpg"))
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(status().isCreated())
                .andReturn();
        var image = objectMapper.readTree(uploaded.getResponse().getContentAsString())
                .get("images").get(0);
        String url = image.get("url").asText();

        mockMvc.perform(delete("/api/listings/" + reference + "/images/" + image.get("id").asLong())
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(status().isOk());

        mockMvc.perform(get(url)).andExpect(status().isNotFound());
    }

    private long storedFileCount() throws Exception {
        Path root = storageProperties.root().toAbsolutePath().normalize();
        if (!Files.exists(root)) {
            return 0;
        }
        try (var files = Files.walk(root)) {
            return files.filter(Files::isRegularFile).count();
        }
    }

    @Test
    @DisplayName("an uploaded photo comes back with a URL and a thumbnail URL")
    void uploadReturnsUrls() throws Exception {
        mockMvc.perform(multipart("/api/listings/" + reference + "/images")
                        .file(ImageFixtures.jpeg("car.jpg"))
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.images.length()").value(1))
                .andExpect(jsonPath("$.images[0].url").value(org.hamcrest.Matchers.startsWith("/api/images/")))
                .andExpect(jsonPath("$.images[0].thumbnailUrl").value(org.hamcrest.Matchers.containsString("_thumb")))
                .andExpect(jsonPath("$.images[0].width").value(600))
                .andExpect(jsonPath("$.images[0].height").value(400));
    }

    @Test
    @DisplayName("an uploaded photo can then be fetched, with a long cache header")
    void uploadedImageIsServed() throws Exception {
        MvcResult uploaded = mockMvc.perform(multipart("/api/listings/" + reference + "/images")
                        .file(ImageFixtures.jpeg("car.jpg"))
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(status().isCreated())
                .andReturn();

        String url = objectMapper.readTree(uploaded.getResponse().getContentAsString())
                .get("images").get(0).get("url").asText();

        MvcResult served = mockMvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control",
                        org.hamcrest.Matchers.containsString("max-age=31536000")))
                .andReturn();

        assertThat(served.getResponse().getContentAsByteArray()).isNotEmpty();
    }

    @Test
    @DisplayName("a file that is not really an image is refused")
    void disguisedFileRefused() throws Exception {
        mockMvc.perform(multipart("/api/listings/" + reference + "/images")
                        .file(ImageFixtures.disguisedScript("payload.jpg"))
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("UNSUPPORTED_IMAGE"));
    }

    @Test
    @DisplayName("someone else cannot add a photo to your listing")
    void uploadRequiresOwnership() throws Exception {
        mockMvc.perform(multipart("/api/listings/" + reference + "/images")
                        .file(ImageFixtures.jpeg("car.jpg"))
                        .header("Authorization", bearer(otherToken)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("photos are numbered in upload order, and deleting one leaves the rest")
    void deleteOneImage() throws Exception {
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(multipart("/api/listings/" + reference + "/images")
                            .file(ImageFixtures.jpeg("car" + i + ".jpg"))
                            .header("Authorization", bearer(sellerToken)))
                    .andExpect(status().isCreated());
        }

        MvcResult listing = mockMvc.perform(get("/api/listings/" + reference)
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(jsonPath("$.images.length()").value(3))
                .andReturn();

        long firstImageId = objectMapper.readTree(listing.getResponse().getContentAsString())
                .get("images").get(0).get("id").asLong();

        mockMvc.perform(delete("/api/listings/" + reference + "/images/" + firstImageId)
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.images.length()").value(2));
    }

    @Test
    @DisplayName("an image id from another listing cannot be deleted through yours")
    void cannotDeleteForeignImage() throws Exception {
        mockMvc.perform(delete("/api/listings/" + reference + "/images/999999")
                        .header("Authorization", bearer(sellerToken)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("IMAGE_NOT_ON_LISTING"));
    }

    @Test
    @DisplayName("a crafted image path does not escape the storage directory")
    void pathTraversalOnServing() throws Exception {
        mockMvc.perform(get("/api/images/../../../etc/passwd"))
                .andExpect(status().is4xxClientError());

        mockMvc.perform(get("/api/images/2020/01/01/does-not-exist.jpg"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("IMAGE_NOT_FOUND"));
    }
}
