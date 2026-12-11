package io.souqly.catalog.dto;

import java.util.List;

/** A top-level category with its children, which is how the browse menu is rendered. */
public record CategoryResponse(
        Long id,
        String slug,
        String nameEn,
        String nameAr,
        List<CategoryResponse> children
) {
}
