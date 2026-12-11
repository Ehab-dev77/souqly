package io.souqly.catalog;

import io.souqly.catalog.dto.CategoryResponse;
import io.souqly.shared.error.NotFoundException;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class CategoryService {

    private final CategoryRepository categories;

    public CategoryService(CategoryRepository categories) {
        this.categories = categories;
    }

    /**
     * The whole tree, assembled in memory from a single query. With a handful of rows that is
     * cheaper and simpler than a recursive query, and the result is cached.
     */
    @Cacheable("categoryTree")
    @Transactional(readOnly = true)
    public List<CategoryResponse> tree() {
        List<Category> all = categories.findAllWithParent();

        Map<Long, List<Category>> childrenByParent = new LinkedHashMap<>();
        List<Category> roots = new ArrayList<>();

        for (Category category : all) {
            if (category.isTopLevel()) {
                roots.add(category);
            } else {
                childrenByParent
                        .computeIfAbsent(category.getParent().getId(), key -> new ArrayList<>())
                        .add(category);
            }
        }

        return roots.stream()
                .map(root -> toResponse(root, childrenByParent.getOrDefault(root.getId(), List.of())))
                .toList();
    }

    @Transactional(readOnly = true)
    public Category requireBySlug(String slug) {
        return categories.findBySlug(slug)
                .orElseThrow(() -> new NotFoundException("CATEGORY_NOT_FOUND",
                        "No category with slug " + slug));
    }

    @Transactional(readOnly = true)
    public Category requireById(Long id) {
        return categories.findById(id)
                .orElseThrow(() -> new NotFoundException("CATEGORY_NOT_FOUND",
                        "No category with id " + id));
    }

    /**
     * Searching "Vehicles" must also return listings filed under "Cars", so a category filter
     * expands to the category itself plus its children.
     */
    @Transactional(readOnly = true)
    public List<Long> idWithDescendants(Long categoryId) {
        List<Long> ids = categories.findIdWithDescendants(categoryId);
        if (ids.isEmpty()) {
            throw new NotFoundException("CATEGORY_NOT_FOUND", "No category with id " + categoryId);
        }
        return ids;
    }

    private CategoryResponse toResponse(Category category, List<Category> children) {
        return new CategoryResponse(
                category.getId(),
                category.getSlug(),
                category.getNameEn(),
                category.getNameAr(),
                children.stream()
                        .map(child -> toResponse(child, List.of()))
                        .toList());
    }
}
