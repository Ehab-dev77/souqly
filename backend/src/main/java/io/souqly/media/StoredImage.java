package io.souqly.media;

/** The result of storing one upload: where the two files went and what they contain. */
public record StoredImage(
        String storageKey,
        String thumbKey,
        String contentType,
        long sizeBytes,
        int width,
        int height
) {
}
