package io.souqly.demo;

import io.souqly.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestPropertySource(properties = "souqly.demo.enabled=true")
class DemoDataSeederIT extends IntegrationTest {

    @Autowired
    private DemoDataSeeder seeder;

    @Test
    @DisplayName("the sample catalogue is published, photographed and searchable")
    void seedsASearchableCatalogue() throws Exception {
        int created = seeder.seed();
        assertThat(created).isEqualTo(12);

        mockMvc.perform(get("/api/listings").param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(12))
                .andExpect(jsonPath("$.items[*].thumbnailUrl", everyItem(notNullValue())));

        // Arabic and English text are both indexed: the catalogue mixes them on purpose.
        mockMvc.perform(get("/api/listings").param("q", "honda"))
                .andExpect(jsonPath("$.totalItems").value(1));
        mockMvc.perform(get("/api/listings").param("q", "شقة"))
                .andExpect(jsonPath("$.totalItems").value(1));
    }

    @Test
    @DisplayName("running it again changes nothing")
    void isIdempotent() throws Exception {
        seeder.seed();

        assertThat(seeder.seed()).isZero();
        mockMvc.perform(get("/api/listings"))
                .andExpect(jsonPath("$.totalItems").value(12));
    }

    @Test
    @DisplayName("a sample seller can sign in with the documented password")
    void sampleSellerCanSignIn() throws Exception {
        seeder.seed();

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"mona@demo.souqly.local","password":"%s"}
                                """.formatted(DemoDataSeeder.DEMO_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account.displayName").value("Mona Adel"));
    }
}
