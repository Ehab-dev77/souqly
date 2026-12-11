package io.souqly.media;

import io.souqly.shared.error.BadRequestException;
import io.souqly.support.ImageFixtures;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.unit.DataSize;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The upload path is where untrusted bytes and untrusted names arrive, so these tests are
 * mostly about what the service refuses.
 */
class ImageStorageServiceTest {

    private ImageStorageService service(Path root) throws IOException {
        return new ImageStorageService(
                new StorageProperties(root, DataSize.ofMegabytes(5), 200));
    }

    @Test
    @DisplayName("a real JPEG is stored with a generated key and a thumbnail")
    void storesImageAndThumbnail(@TempDir Path root) throws Exception {
        ImageStorageService service = service(root);

        StoredImage stored = service.store(ImageFixtures.jpeg("holiday photo.jpg"));

        assertThat(stored.width()).isEqualTo(600);
        assertThat(stored.height()).isEqualTo(400);
        assertThat(stored.contentType()).isEqualTo("image/jpeg");
        assertThat(service.locate(stored.storageKey())).isPresent();
        assertThat(service.locate(stored.thumbKey())).isPresent();
    }

    @Test
    @DisplayName("the client's filename is discarded entirely")
    void filenameIsNotUsed(@TempDir Path root) throws Exception {
        ImageStorageService service = service(root);

        StoredImage stored = service.store(new MockMultipartFile(
                "file", "../../../etc/passwd.jpg", "image/jpeg", ImageFixtures.jpegBytes(80, 60)));

        assertThat(stored.storageKey())
                .as("nothing from the uploaded name may survive into the key")
                .doesNotContain("..")
                .doesNotContain("passwd");
        assertThat(service.locate(stored.storageKey())).isPresent();
    }

    @Test
    @DisplayName("a thumbnail is scaled down to the configured edge, keeping its shape")
    void thumbnailIsScaled(@TempDir Path root) throws Exception {
        ImageStorageService service = service(root);

        StoredImage stored = service.store(ImageFixtures.largeJpeg("big.jpg", 2000, 1000));
        Path thumb = service.locate(stored.thumbKey()).orElseThrow();
        var thumbnail = javax.imageio.ImageIO.read(thumb.toFile());

        assertThat(thumbnail.getWidth()).isEqualTo(200);
        assertThat(thumbnail.getHeight()).isEqualTo(100);
        assertThat(stored.width()).as("the original is stored at full size").isEqualTo(2000);
    }

    @Test
    @DisplayName("a smaller image is not blown up to the thumbnail size")
    void smallImageIsNotUpscaled(@TempDir Path root) throws Exception {
        ImageStorageService service = service(root);

        StoredImage stored = service.store(ImageFixtures.largeJpeg("small.jpg", 50, 40));
        var thumbnail = javax.imageio.ImageIO.read(
                service.locate(stored.thumbKey()).orElseThrow().toFile());

        assertThat(thumbnail.getWidth()).isEqualTo(50);
    }

    @Test
    @DisplayName("a file that only claims to be an image is rejected")
    void rejectsDisguisedFile(@TempDir Path root) throws Exception {
        ImageStorageService service = service(root);

        assertThatThrownBy(() -> service.store(ImageFixtures.disguisedScript("payload.jpg")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Only JPEG");
    }

    @Test
    @DisplayName("an empty upload is rejected")
    void rejectsEmptyUpload(@TempDir Path root) throws Exception {
        assertThatThrownBy(() -> service(root).store(ImageFixtures.empty()))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("No image");
    }

    @Test
    @DisplayName("an upload over the size limit is rejected before it is decoded")
    void rejectsOversizedUpload(@TempDir Path root) throws Exception {
        ImageStorageService tiny = new ImageStorageService(
                new StorageProperties(root, DataSize.ofBytes(100), 200));

        assertThatThrownBy(() -> tiny.store(ImageFixtures.jpeg("photo.jpg")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("or smaller");
    }

    @Test
    @DisplayName("a small file declaring huge dimensions is refused before it is decoded")
    void rejectsDecompressionBomb(@TempDir Path root) throws Exception {
        ImageStorageService service = service(root);
        // 6000 × 5000 is 30 megapixels: 120 MB decoded, from a file of a few kilobytes.
        byte[] bomb = ImageFixtures.blankOneBitPngBytes(6000, 5000);
        assertThat(bomb.length).as("the file is well inside the byte limit").isLessThan(1024 * 1024);

        assertThatThrownBy(() -> service.store(
                new MockMultipartFile("file", "bomb.png", "image/png", bomb)))
                .isInstanceOfSatisfying(BadRequestException.class,
                        e -> assertThat(e.getCode()).isEqualTo("IMAGE_TOO_LARGE"));

        try (var stored = Files.walk(root)) {
            assertThat(stored.filter(Files::isRegularFile)).as("nothing written to disk").isEmpty();
        }
    }

    @Test
    @DisplayName("bytes with an image signature but no readable image are rejected")
    void rejectsTruncatedImage(@TempDir Path root) throws Exception {
        byte[] jpeg = ImageFixtures.jpegBytes(80, 60);
        byte[] truncated = java.util.Arrays.copyOf(jpeg, 20);

        assertThatThrownBy(() -> service(root).store(
                new MockMultipartFile("file", "cut.jpg", "image/jpeg", truncated)))
                .isInstanceOfSatisfying(BadRequestException.class,
                        e -> assertThat(e.getCode()).isEqualTo("CORRUPT_IMAGE"));
    }

    @Test
    @DisplayName("a WebP upload is refused as unsupported, not reported as corrupt")
    void rejectsWebpClearly(@TempDir Path root) throws Exception {
        assertThatThrownBy(() -> service(root).store(new MockMultipartFile(
                "file", "photo.webp", "image/webp", ImageFixtures.webpSignatureBytes())))
                .isInstanceOfSatisfying(BadRequestException.class, e -> {
                    assertThat(e.getCode()).isEqualTo("UNSUPPORTED_IMAGE");
                    assertThat(e.getMessage()).contains("WebP");
                });
    }

    @Test
    @DisplayName("a GIF's thumbnail is a JPEG and its key says so")
    void gifThumbnailIsJpeg(@TempDir Path root) throws Exception {
        ImageStorageService service = service(root);

        StoredImage stored = service.store(new MockMultipartFile(
                "file", "anim.gif", "image/gif", ImageFixtures.gifBytes(300, 200)));

        assertThat(stored.contentType()).isEqualTo("image/gif");
        assertThat(stored.storageKey()).endsWith(".gif");
        assertThat(stored.thumbKey()).endsWith("_thumb.jpg");

        byte[] thumb = Files.readAllBytes(service.locate(stored.thumbKey()).orElseThrow());
        assertThat(ImageFormat.detect(thumb)).as("the thumbnail's bytes").contains(ImageFormat.JPEG);
    }

    @Test
    @DisplayName("a PNG with transparency is accepted and flattened for its thumbnail")
    void acceptsTransparentPng(@TempDir Path root) throws Exception {
        ImageStorageService service = service(root);

        StoredImage stored = service.store(new MockMultipartFile(
                "file", "logo.png", "image/png", ImageFixtures.pngBytes(300, 300)));

        assertThat(stored.contentType()).isEqualTo("image/png");
        assertThat(service.locate(stored.thumbKey())).isPresent();
    }

    @Test
    @DisplayName("a key that climbs out of the storage root resolves to nothing")
    void rejectsPathTraversalOnRead(@TempDir Path root) throws Exception {
        ImageStorageService service = service(root);
        Files.writeString(root.getParent().resolve("secret.txt"), "do not serve me");

        assertThat(service.locate("../secret.txt")).isEmpty();
        assertThat(service.locate("../../etc/passwd")).isEmpty();
        assertThat(service.locate("")).isEmpty();
    }

    @Test
    @DisplayName("deleting is forgiving: a missing file is not an error")
    void deleteIsForgiving(@TempDir Path root) throws Exception {
        ImageStorageService service = service(root);
        StoredImage stored = service.store(ImageFixtures.jpeg("photo.jpg"));

        service.delete(stored.storageKey(), stored.thumbKey());
        service.delete(stored.storageKey());
        service.delete("2020/01/01/nothing-here.jpg");

        assertThat(service.locate(stored.storageKey())).isEmpty();
    }
}
