package io.souqly.catalog;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    Optional<Category> findBySlug(String slug);

    /** Fetches the whole tree in one query: it is small and changes rarely. */
    @Query("SELECT c FROM Category c LEFT JOIN FETCH c.parent ORDER BY c.sortOrder, c.nameEn")
    List<Category> findAllWithParent();

    @Query("SELECT c.id FROM Category c WHERE c.id = :id OR c.parent.id = :id")
    List<Long> findIdWithDescendants(@Param("id") Long id);
}
