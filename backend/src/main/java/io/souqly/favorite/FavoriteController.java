package io.souqly.favorite;

import io.souqly.listing.dto.ListingSummary;
import io.souqly.shared.security.AuthenticatedUser;
import io.souqly.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Favourites")
@RestController
@RequestMapping("/api/favorites")
public class FavoriteController {

    private final FavoriteService favoriteService;

    public FavoriteController(FavoriteService favoriteService) {
        this.favoriteService = favoriteService;
    }

    @Operation(summary = "Your saved listings")
    @GetMapping
    public PageResponse<ListingSummary> list(@AuthenticationPrincipal AuthenticatedUser user,
                                             @RequestParam(defaultValue = "0") @Min(0) int page,
                                             @RequestParam(defaultValue = "20") @Min(1) int size) {
        return favoriteService.list(user.id(), PageRequest.of(page, Math.min(size, 50)));
    }

    @Operation(summary = "Save a listing. Calling it twice is the same as calling it once.")
    @PutMapping("/{reference}")
    public ResponseEntity<Void> add(@AuthenticationPrincipal AuthenticatedUser user,
                                    @PathVariable String reference) {
        favoriteService.add(user.id(), reference);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Remove a saved listing")
    @DeleteMapping("/{reference}")
    public ResponseEntity<Void> remove(@AuthenticationPrincipal AuthenticatedUser user,
                                       @PathVariable String reference) {
        favoriteService.remove(user.id(), reference);
        return ResponseEntity.noContent().build();
    }
}
