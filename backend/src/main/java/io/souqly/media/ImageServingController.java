package io.souqly.media;

import io.souqly.shared.error.NotFoundException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.HandlerMapping;

import jakarta.servlet.http.HttpServletRequest;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

/**
 * Serves stored images.
 *
 * <p>In production this would sit behind a CDN and the application would hand out signed URLs
 * instead; serving the bytes from the application is the right amount of machinery for one box,
 * and the long cache header means each file is fetched once per browser. Keys are immutable —
 * editing a listing uploads a new file — so the cache can be told to keep them indefinitely.
 */
@Tag(name = "Images")
@RestController
@RequestMapping("/api/images")
public class ImageServingController {

    private final ImageStorageService storage;

    public ImageServingController(ImageStorageService storage) {
        this.storage = storage;
    }

    @Operation(summary = "Fetch a stored image by its key")
    @GetMapping("/**")
    public ResponseEntity<Resource> serve(HttpServletRequest request) {
        String fullPath = (String) request.getAttribute(
                HandlerMapping.PATH_WITHIN_HANDLER_MAPPING_ATTRIBUTE);
        String key = fullPath == null ? "" : fullPath.replaceFirst("^/api/images/", "");

        Path file = storage.locate(key)
                .orElseThrow(() -> new NotFoundException("IMAGE_NOT_FOUND", "No such image"));

        MediaType contentType = probeContentType(file);

        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .contentType(contentType)
                .body(new FileSystemResource(file));
    }

    private MediaType probeContentType(Path file) {
        try {
            String probed = Files.probeContentType(file);
            return probed == null ? MediaType.APPLICATION_OCTET_STREAM : MediaType.parseMediaType(probed);
        } catch (Exception e) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }
}
