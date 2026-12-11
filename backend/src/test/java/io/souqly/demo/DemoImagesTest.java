package io.souqly.demo;

import io.souqly.media.ImageStorageService;
import io.souqly.media.StorageProperties;
import io.souqly.media.StoredImage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.util.unit.DataSize;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class DemoImagesTest {

    @Test
    @DisplayName("a sample photo passes the same validation as an upload")
    void photoIsAcceptedByStorage(@TempDir Path root) throws Exception {
        ImageStorageService storage = new ImageStorageService(
                new StorageProperties(root, DataSize.ofMegabytes(5), 400));

        StoredImage stored = storage.store(DemoImages.photo("cars", 1));

        assertThat(stored.contentType()).isEqualTo("image/jpeg");
        assertThat(stored.width()).isEqualTo(800);
        assertThat(storage.locate(stored.thumbKey())).isPresent();
    }

    @Test
    @DisplayName("two photos of one advert are not the same picture")
    void photosDifferBySeed() {
        assertThat(DemoImages.photo("cars", 1)).isNotEqualTo(DemoImages.photo("cars", 2));
    }

    @Test
    @DisplayName("an unknown category still gets a photo")
    void unknownCategory() {
        assertThat(DemoImages.photo("no-such-category", 0)).isNotEmpty();
    }
}
