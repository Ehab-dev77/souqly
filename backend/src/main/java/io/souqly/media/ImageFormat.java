package io.souqly.media;

import java.util.Arrays;

/**
 * The image types accepted, identified by their leading bytes rather than by the declared
 * content type or the file extension.
 *
 * <p>Both of those come from the client: a file called {@code photo.jpg} sent as
 * {@code image/jpeg} can hold anything at all, including a script someone hopes will be served
 * back and executed. Reading the actual bytes is the only check worth making.
 */
public enum ImageFormat {

    JPEG("image/jpeg", "jpg", new int[]{0xFF, 0xD8, 0xFF}),
    PNG("image/png", "png", new int[]{0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}),
    GIF("image/gif", "gif", new int[]{0x47, 0x49, 0x46, 0x38});

    private final String contentType;
    private final String extension;
    private final int[] magic;

    ImageFormat(String contentType, String extension, int[] magic) {
        this.contentType = contentType;
        this.extension = extension;
        this.magic = magic;
    }

    public String contentType() {
        return contentType;
    }

    public String extension() {
        return extension;
    }

    /** @return the format whose signature the bytes carry, or empty when none does. */
    public static java.util.Optional<ImageFormat> detect(byte[] head) {
        return Arrays.stream(values())
                .filter(format -> format.matches(head))
                .findFirst();
    }

    private boolean matches(byte[] head) {
        if (head == null || head.length < magic.length) {
            return false;
        }
        for (int i = 0; i < magic.length; i++) {
            if ((head[i] & 0xFF) != magic[i]) {
                return false;
            }
        }
        return true;
    }

    /** WebP needs a two-part check, so it is handled separately from the simple prefixes. */
    public static boolean isWebp(byte[] head) {
        return head != null && head.length >= 12
                && (head[0] & 0xFF) == 0x52 && (head[1] & 0xFF) == 0x49
                && (head[2] & 0xFF) == 0x46 && (head[3] & 0xFF) == 0x46
                && (head[8] & 0xFF) == 0x57 && (head[9] & 0xFF) == 0x45
                && (head[10] & 0xFF) == 0x42 && (head[11] & 0xFF) == 0x50;
    }
}
