package io.souqly.listing.dto;

import io.souqly.listing.Governorate;
import io.souqly.listing.ItemCondition;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record UpdateListingRequest(

        @NotBlank(message = "categorySlug is required")
        String categorySlug,

        @NotBlank(message = "title is required")
        @Size(min = 6, max = 140)
        String title,

        @NotBlank(message = "description is required")
        @Size(min = 20, max = 4000)
        String description,

        @NotNull(message = "price is required")
        @DecimalMin("0.0")
        @DecimalMax("999999999.99")
        @Digits(integer = 9, fraction = 2)
        BigDecimal price,

        boolean negotiable,

        @NotNull(message = "condition is required")
        ItemCondition condition,

        @NotNull(message = "governorate is required")
        Governorate governorate,

        @Size(max = 80)
        String area
) {
}
