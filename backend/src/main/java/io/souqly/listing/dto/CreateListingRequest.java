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

public record CreateListingRequest(

        @NotBlank(message = "categorySlug is required")
        String categorySlug,

        @NotBlank(message = "title is required")
        @Size(min = 6, max = 140, message = "title must be 6 to 140 characters")
        String title,

        @NotBlank(message = "description is required")
        @Size(min = 20, max = 4000, message = "description must be 20 to 4000 characters")
        String description,

        @NotNull(message = "price is required")
        @DecimalMin(value = "0.0", message = "price cannot be negative")
        @DecimalMax(value = "999999999.99", message = "price is unrealistically high")
        @Digits(integer = 9, fraction = 2, message = "price may have at most 2 decimal places")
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
