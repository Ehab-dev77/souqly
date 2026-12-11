package io.souqly.support;

/** Request bodies the listing tests post, kept out of the tests themselves. */
public final class ListingFixtures {

    private ListingFixtures() {
    }

    public static String createRequest(String categorySlug, String title, String description,
                                       String price, String governorate, String condition) {
        return """
                {
                  "categorySlug": "%s",
                  "title": "%s",
                  "description": "%s",
                  "price": %s,
                  "negotiable": true,
                  "condition": "%s",
                  "governorate": "%s",
                  "area": "Smouha"
                }
                """.formatted(categorySlug, title, description, price, condition, governorate);
    }

    public static String car(String title, String description, String price) {
        return createRequest("cars", title, description, price, "ALEXANDRIA", "USED_GOOD");
    }

    public static String laptop(String title, String description, String price) {
        return createRequest("laptops", title, description, price, "CAIRO", "USED_LIKE_NEW");
    }
}
