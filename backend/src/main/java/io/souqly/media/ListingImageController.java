package io.souqly.media;

import io.souqly.listing.Listing;
import io.souqly.listing.ListingImage;
import io.souqly.listing.ListingRepository;
import io.souqly.listing.ListingService;
import io.souqly.listing.dto.ListingDetail;
import io.souqly.shared.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Listing images")
@RestController
@RequestMapping("/api/listings/{reference}/images")
public class ListingImageController {

    private final ListingService listingService;
    private final ListingRepository listings;
    private final ImageStorageService storage;

    public ListingImageController(ListingService listingService,
                                  ListingRepository listings,
                                  ImageStorageService storage) {
        this.listingService = listingService;
        this.listings = listings;
        this.storage = storage;
    }

    @Operation(summary = "Attach a photo to a listing you own")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    public ResponseEntity<ListingDetail> upload(@PathVariable String reference,
                                                @AuthenticationPrincipal AuthenticatedUser user,
                                                @RequestParam("file") MultipartFile file) {

        Listing listing = listingService.requireManageable(reference, user);
        listing.ensureRoomForAnotherImage();

        // Stored before the entity is touched, so a rejected file never leaves a half-written row.
        StoredImage stored = storage.store(file);

        // The files are on disk now, but the row is not committed yet. If anything from here on
        // fails — the entity rejects the image, or a concurrent upload wins the version check at
        // commit — the transaction rolls back and the files would be left with nothing pointing
        // at them.
        afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK,
                () -> storage.delete(stored.storageKey(), stored.thumbKey()));

        listing.addImage(stored.storageKey(), stored.thumbKey(), stored.contentType(),
                stored.sizeBytes(), stored.width(), stored.height());

        listings.save(listing);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ListingDetail.from(listing, false, user.id()));
    }

    @Operation(summary = "Remove a photo from a listing you own")
    @DeleteMapping("/{imageId}")
    @Transactional
    public ListingDetail delete(@PathVariable String reference,
                                @PathVariable Long imageId,
                                @AuthenticationPrincipal AuthenticatedUser user) {

        Listing listing = listingService.requireManageable(reference, user);
        ListingImage removed = listing.removeImage(imageId);
        listings.save(listing);

        // Only once the row is really gone. Deleting the files first and then failing to commit
        // would leave a listing pointing at images that no longer exist; deleting them after a
        // commit can at worst leave wasted disk, never a broken listing.
        afterCompletion(TransactionSynchronization.STATUS_COMMITTED,
                () -> storage.delete(removed.getStorageKey(), removed.getThumbKey()));

        return ListingDetail.from(listing, false, user.id());
    }

    /** Runs {@code action} once the current transaction finishes with the given outcome. */
    private static void afterCompletion(int outcome, Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == outcome) {
                    action.run();
                }
            }
        });
    }
}
