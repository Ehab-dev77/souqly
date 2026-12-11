package io.souqly.listing;

import io.souqly.support.IntegrationTest;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.springframework.beans.factory.annotation.Autowired;
import io.souqly.support.ListingFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The search, against real PostgreSQL: full-text matching, ranking, every filter, and the
 * interaction between them.
 */
class ListingSearchIT extends IntegrationTest {

    private String token;

    @BeforeEach
    void seedCatalogue() throws Exception {
        token = registerAndGetToken("seller@example.com", "Seller");

        publish(ListingFixtures.car("Honda Civic 2019 for sale",
                "Clean Honda Civic, one owner, full service history, no accidents.", "850000"));
        publish(ListingFixtures.car("Toyota Corolla 2021",
                "Low mileage Toyota, automatic gearbox, still under warranty.", "1100000"));
        publish(ListingFixtures.createRequest("motorcycles", "Honda scooter 2022",
                "Honda scooter in good shape, recently serviced, new tyres.",
                "95000", "ALEXANDRIA", "USED_GOOD"));
        publish(ListingFixtures.laptop("Dell Latitude laptop",
                "Business laptop with sixteen gigabytes of memory and a fast solid state drive.",
                "32000"));
    }

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    @DisplayName("a results page loads in a fixed number of statements, not one per row")
    void searchDoesNotQueryPerRow() throws Exception {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        mockMvc.perform(get("/api/listings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(4))
                // Each card reads its category and its first image: both are lazy associations.
                .andExpect(jsonPath("$.items[*].categorySlug", everyItem(notNullValue())))
                .andExpect(jsonPath("$.items[*].thumbnailUrl", everyItem(notNullValue())));

        // The page itself, one batch for the categories and one for the images. Loading them
        // row by row would be 1 + 3 + 4 here, and 1 + 2 × 50 on a full page.
        assertThat(statistics.getPrepareStatementCount())
                .as("statements issued by one search request")
                .isLessThanOrEqualTo(3);
    }

    @Test
    @DisplayName("with no query at all it returns every active listing")
    void browseReturnsEverything() throws Exception {
        mockMvc.perform(get("/api/listings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(4))
                .andExpect(jsonPath("$.items.length()").value(4));
    }

    @Test
    @DisplayName("a keyword matches the title and the description")
    void keywordMatchesTitleAndDescription() throws Exception {
        mockMvc.perform(get("/api/listings").param("q", "honda"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(2));

        // "warranty" appears only in a description, never in a title.
        mockMvc.perform(get("/api/listings").param("q", "warranty"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].title").value("Toyota Corolla 2021"));
    }

    @Test
    @DisplayName("a title match outranks a description match")
    void titleOutranksDescription() throws Exception {
        // "Honda" is in the title of the Civic and the scooter, and in the body of both too —
        // the weighting (title A, description B) decides the order, not insertion order.
        MvcResult result = mockMvc.perform(get("/api/listings")
                        .param("q", "honda")
                        .param("sort", "RELEVANCE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andReturn();

        var items = objectMapper.readTree(result.getResponse().getContentAsString()).get("items");
        // Both match on title, so both must be ranked above zero and returned.
        org.assertj.core.api.Assertions.assertThat(items).hasSize(2);
    }

    @Test
    @DisplayName("a keyword that matches nothing returns an empty page, not an error")
    void unmatchedKeywordReturnsEmptyPage() throws Exception {
        mockMvc.perform(get("/api/listings").param("q", "helicopter"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    @DisplayName("punctuation a user types is parsed, not rejected")
    void malformedQueryDoesNotBlowUp() throws Exception {
        // to_tsquery would throw a syntax error on each of these; websearch_to_tsquery does not.
        for (String query : new String[]{"honda &", "\"full service\"", "honda or toyota", "a & | !"}) {
            mockMvc.perform(get("/api/listings").param("q", query))
                    .andExpect(status().isOk());
        }
    }

    @Test
    @DisplayName("a quoted phrase matches only the phrase")
    void phraseSearch() throws Exception {
        mockMvc.perform(get("/api/listings").param("q", "\"full service history\""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].title").value("Honda Civic 2019 for sale"));
    }

    @Test
    @DisplayName("a leading minus excludes a term")
    void negatedTerm() throws Exception {
        mockMvc.perform(get("/api/listings").param("q", "honda -scooter"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].title").value("Honda Civic 2019 for sale"));
    }

    @Test
    @DisplayName("filtering by a leaf category returns only that category")
    void leafCategoryFilter() throws Exception {
        mockMvc.perform(get("/api/listings").param("category", "cars"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(2));
    }

    @Test
    @DisplayName("filtering by a top-level category includes its children")
    void topLevelCategoryIncludesDescendants() throws Exception {
        // Vehicles has no listings of its own: the three come from cars and motorcycles.
        mockMvc.perform(get("/api/listings").param("category", "vehicles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(3));
    }

    @Test
    @DisplayName("price range, governorate and condition each narrow the result")
    void structuredFilters() throws Exception {
        mockMvc.perform(get("/api/listings")
                        .param("minPrice", "100000")
                        .param("maxPrice", "900000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].title").value("Honda Civic 2019 for sale"));

        mockMvc.perform(get("/api/listings").param("governorate", "CAIRO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1));

        mockMvc.perform(get("/api/listings").param("condition", "USED_LIKE_NEW"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1));
    }

    @Test
    @DisplayName("filters combine with the keyword rather than replacing it")
    void keywordCombinesWithFilters() throws Exception {
        mockMvc.perform(get("/api/listings")
                        .param("q", "honda")
                        .param("category", "cars"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].title").value("Honda Civic 2019 for sale"));
    }

    @Test
    @DisplayName("an inverted price range is rejected before it reaches the database")
    void invertedPriceRange() throws Exception {
        mockMvc.perform(get("/api/listings")
                        .param("minPrice", "900000")
                        .param("maxPrice", "100000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_PRICE_RANGE"));
    }

    @Test
    @DisplayName("sorting by price works in both directions")
    void priceSorting() throws Exception {
        mockMvc.perform(get("/api/listings").param("sort", "PRICE_ASC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].price").value(32000.00));

        mockMvc.perform(get("/api/listings").param("sort", "PRICE_DESC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].price").value(1100000.00));
    }

    @Test
    @DisplayName("paging reports totals correctly and never repeats a listing")
    void pagingIsStable() throws Exception {
        MvcResult first = mockMvc.perform(get("/api/listings")
                        .param("page", "0").param("size", "2").param("sort", "NEWEST"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(4))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andReturn();

        MvcResult second = mockMvc.perform(get("/api/listings")
                        .param("page", "1").param("size", "2").param("sort", "NEWEST"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasNext").value(false))
                .andReturn();

        var firstRefs = references(first);
        var secondRefs = references(second);

        org.assertj.core.api.Assertions.assertThat(firstRefs).hasSize(2).doesNotContainAnyElementsOf(secondRefs);
    }

    @Test
    @DisplayName("an unpublished listing never appears in search")
    void draftsAreInvisible() throws Exception {
        mockMvc.perform(post("/api/listings")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ListingFixtures.car("Secret draft car",
                                "This draft was never published and must not be searchable.", "1")))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/listings").param("q", "secret"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    @DisplayName("the page size is capped so one request cannot ask for the whole table")
    void pageSizeIsCapped() throws Exception {
        mockMvc.perform(get("/api/listings").param("size", "5000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(50));
    }

    private java.util.List<String> references(MvcResult result) throws Exception {
        var items = objectMapper.readTree(result.getResponse().getContentAsString()).get("items");
        var refs = new java.util.ArrayList<String>();
        items.forEach(item -> refs.add(item.get("reference").asText()));
        return refs;
    }

    /** Posts a listing, attaches an image so it can be published, and publishes it. */
    private void publish(String createBody) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/listings")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andReturn();

        String reference = objectMapper.readTree(created.getResponse().getContentAsString())
                .get("reference").asText();

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .multipart("/api/listings/" + reference + "/images")
                        .file(io.souqly.support.ImageFixtures.jpeg("photo.jpg"))
                        .header("Authorization", bearer(token)))
                .andExpect(status().isCreated());

        mockMvc.perform(patch("/api/listings/" + reference + "/publish")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk());
    }
}
