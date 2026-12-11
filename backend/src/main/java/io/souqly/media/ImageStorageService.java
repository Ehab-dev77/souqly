package io.souqly.media;

import io.souqly.shared.error.BadRequestException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.Iterator;
import java.util.Optional;
import java.util.UUID;

/**
 * Stores uploaded images on disk and generates a thumbnail for each.
 *
 * <p>Two rules shape this class. First, nothing the client sends is used to build a path: the
 * storage key is generated here, so a filename like {@code ../../../etc/passwd} is simply
 * discarded along with the rest of the original name. Second, the file's real bytes decide
 * whether it is an image, not its declared type.
 */
@Service
public class ImageStorageService {

    private static final Logger log = LoggerFactory.getLogger(ImageStorageService.class);

    /** Enough bytes to cover the longest signature checked. */
    private static final int MAGIC_BYTES = 16;

    /**
     * The largest image decoded, in pixels: about 100 MB in memory. Well above any phone photo
     * that fits the upload limit, far below what a crafted file can declare.
     */
    static final long MAX_PIXELS = 25_000_000L;

    private final StorageProperties properties;
    private final Path root;

    public ImageStorageService(StorageProperties properties) throws IOException {
        this.properties = properties;
        this.root = properties.root().toAbsolutePath().normalize();
        Files.createDirectories(this.root);
        log.info("Image storage root: {}", this.root);
    }

    /**
     * Validates, stores and thumbnails one upload.
     *
     * @throws BadRequestException when the file is empty, too large, or not an image
     */
    public StoredImage store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("EMPTY_FILE", "No image was uploaded");
        }
        // Checked on the declared size first, so an oversized upload is refused before it is
        // read into memory.
        requireWithinSizeLimit(file.getSize());
        return store(readAll(file));
    }

    /**
     * Validates, stores and thumbnails an image already in memory. The same checks as an upload:
     * the bytes, not the caller, decide whether this is an image.
     *
     * @throws BadRequestException when the bytes are empty, too large, or not an image
     */
    public StoredImage store(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new BadRequestException("EMPTY_FILE", "No image was uploaded");
        }
        requireWithinSizeLimit(bytes.length);

        ImageFormat format = detectFormat(bytes);

        BufferedImage image = decode(bytes);

        // The key is built entirely from values generated here. Dated folders keep any single
        // directory small enough to list, which matters once there are a hundred thousand files.
        LocalDate today = LocalDate.now();
        String name = UUID.randomUUID().toString().replace("-", "");
        String folder = "%d/%02d/%02d".formatted(today.getYear(), today.getMonthValue(),
                today.getDayOfMonth());
        String storageKey = "%s/%s.%s".formatted(folder, name, format.extension());
        // Thumbnails are flattened to RGB and written as PNG or JPEG, never GIF, so the key's
        // extension must name what is actually written: it decides the served content type.
        String thumbFormat = format == ImageFormat.PNG ? "png" : "jpg";
        String thumbKey = "%s/%s_thumb.%s".formatted(folder, name, thumbFormat);

        try {
            Path target = resolveInsideRoot(storageKey);
            Files.createDirectories(target.getParent());
            try (InputStream in = new ByteArrayInputStream(bytes)) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }

            BufferedImage thumbnail = scaleToFit(image, properties.thumbnailMaxEdge());
            Path thumbTarget = resolveInsideRoot(thumbKey);
            ImageIO.write(thumbnail, thumbFormat, thumbTarget.toFile());

            return new StoredImage(storageKey, thumbKey, format.contentType(), bytes.length,
                    image.getWidth(), image.getHeight());

        } catch (IOException e) {
            throw new IllegalStateException("Could not store the uploaded image", e);
        }
    }

    private void requireWithinSizeLimit(long sizeBytes) {
        long maxBytes = properties.maxFileSize().toBytes();
        if (sizeBytes > maxBytes) {
            throw new BadRequestException("FILE_TOO_LARGE",
                    "Images must be %d MB or smaller".formatted(maxBytes / (1024 * 1024)));
        }
    }

    /** Reads a stored file for serving. */
    public Optional<Path> locate(String key) {
        try {
            Path path = resolveInsideRoot(key);
            return Files.isRegularFile(path) ? Optional.of(path) : Optional.empty();
        } catch (BadRequestException e) {
            // A key that escapes the root is treated as "not found", not as an error worth
            // reporting back: there is no legitimate request that produces one.
            log.warn("Rejected suspicious image key: {}", key);
            return Optional.empty();
        }
    }

    public void delete(String... keys) {
        for (String key : keys) {
            try {
                Files.deleteIfExists(resolveInsideRoot(key));
            } catch (IOException | BadRequestException e) {
                // A missing file is not worth failing a request the user already succeeded at.
                log.warn("Could not delete image {}: {}", key, e.getMessage());
            }
        }
    }

    /**
     * Resolves a key under the storage root and proves it stayed there.
     *
     * <p>{@code normalize} collapses any {@code ..} segments, and the {@code startsWith} check
     * afterwards is what actually enforces the boundary — resolving alone would happily produce
     * a path outside the root.
     */
    private Path resolveInsideRoot(String key) {
        if (key == null || key.isBlank()) {
            throw new BadRequestException("INVALID_IMAGE_KEY", "No image key given");
        }
        Path resolved = root.resolve(key).normalize();
        if (!resolved.startsWith(root)) {
            throw new BadRequestException("INVALID_IMAGE_KEY", "That image key is not valid");
        }
        return resolved;
    }

    private ImageFormat detectFormat(byte[] bytes) {
        byte[] head = new byte[Math.min(MAGIC_BYTES, bytes.length)];
        System.arraycopy(bytes, 0, head, 0, head.length);

        if (ImageFormat.isWebp(head)) {
            // The JDK's ImageIO has no WebP reader, so a WebP upload could never be decoded or
            // thumbnailed. Saying so is better than reporting a perfectly good file as corrupt.
            // Supporting it means adding a reader plugin such as TwelveMonkeys imageio-webp.
            throw new BadRequestException("UNSUPPORTED_IMAGE",
                    "WebP images are not supported yet. Please upload a JPEG, PNG or GIF");
        }
        return ImageFormat.detect(head).orElseThrow(() -> new BadRequestException(
                "UNSUPPORTED_IMAGE", "Only JPEG, PNG and GIF images are accepted"));
    }

    /**
     * Decodes the upload, refusing it first if it would be too large to hold in memory.
     *
     * <p>The byte limit does not bound the decoded size: a PNG of a few kilobytes can declare
     * 30000 × 30000 pixels, which is 3.6 GB once decoded. The dimensions are read from the header,
     * which costs nothing, and the pixels are decoded only if they are within
     * {@link #MAX_PIXELS}.
     */
    private BufferedImage decode(byte[] bytes) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = in == null ? null : ImageIO.getImageReaders(in);
            if (readers == null || !readers.hasNext()) {
                throw corruptImage();
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                long width = reader.getWidth(0);
                long height = reader.getHeight(0);
                if (width <= 0 || height <= 0) {
                    throw corruptImage();
                }
                if (width * height > MAX_PIXELS) {
                    throw new BadRequestException("IMAGE_TOO_LARGE",
                            "Images must be at most %d megapixels".formatted(MAX_PIXELS / 1_000_000));
                }
                BufferedImage image = reader.read(0);
                if (image == null) {
                    throw corruptImage();
                }
                return image;
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw corruptImage();
        }
    }

    private static BadRequestException corruptImage() {
        return new BadRequestException("CORRUPT_IMAGE", "That image could not be read");
    }

    /** Scales so the longest edge fits {@code maxEdge}, keeping the aspect ratio. */
    private BufferedImage scaleToFit(BufferedImage source, int maxEdge) {
        int width = source.getWidth();
        int height = source.getHeight();

        if (width <= maxEdge && height <= maxEdge) {
            return toRgb(source);
        }

        double scale = (double) maxEdge / Math.max(width, height);
        int targetWidth = Math.max(1, (int) Math.round(width * scale));
        int targetHeight = Math.max(1, (int) Math.round(height * scale));

        BufferedImage thumbnail =
                new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = thumbnail.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING,
                    RenderingHints.VALUE_RENDER_QUALITY);
            graphics.drawImage(source, 0, 0, targetWidth, targetHeight, null);
        } finally {
            graphics.dispose();
        }
        return thumbnail;
    }

    /** JPEG cannot carry an alpha channel, so a transparent PNG is flattened before writing. */
    private BufferedImage toRgb(BufferedImage source) {
        if (source.getType() == BufferedImage.TYPE_INT_RGB) {
            return source;
        }
        BufferedImage rgb = new BufferedImage(source.getWidth(), source.getHeight(),
                BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = rgb.createGraphics();
        try {
            graphics.drawImage(source, 0, 0, null);
        } finally {
            graphics.dispose();
        }
        return rgb;
    }

    private byte[] readAll(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new BadRequestException("UNREADABLE_UPLOAD", "The upload could not be read");
        }
    }
}
