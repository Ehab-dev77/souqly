package io.souqly.media;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.nio.file.Path;

/**
 * @param root         where image files live. A volume in Docker; object storage in production.
 * @param maxFileSize  largest accepted upload
 * @param thumbnailMaxEdge longest edge of the generated thumbnail, in pixels
 */
@ConfigurationProperties(prefix = "souqly.storage")
public record StorageProperties(Path root, DataSize maxFileSize, int thumbnailMaxEdge) {

    public StorageProperties {
        if (root == null) {
            root = Path.of("./data/images");
        }
        if (maxFileSize == null) {
            maxFileSize = DataSize.ofMegabytes(5);
        }
        if (thumbnailMaxEdge <= 0) {
            thumbnailMaxEdge = 400;
        }
    }
}
