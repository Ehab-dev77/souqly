package io.souqly.support;

import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

/** Builds real image bytes, so the upload path is exercised rather than stubbed. */
public final class ImageFixtures {

    private ImageFixtures() {
    }

    public static MockMultipartFile jpeg(String filename) {
        return new MockMultipartFile("file", filename, "image/jpeg", jpegBytes(600, 400));
    }

    public static MockMultipartFile largeJpeg(String filename, int width, int height) {
        return new MockMultipartFile("file", filename, "image/jpeg", jpegBytes(width, height));
    }

    /** A file that claims to be an image but is not one — the magic-byte check must reject it. */
    public static MockMultipartFile disguisedScript(String filename) {
        return new MockMultipartFile("file", filename, "image/jpeg",
                "<?php echo 'not an image'; ?>".getBytes());
    }

    public static MockMultipartFile empty() {
        return new MockMultipartFile("file", "empty.jpg", "image/jpeg", new byte[0]);
    }

    public static byte[] jpegBytes(int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(new Color(40, 90, 160));
            graphics.fillRect(0, 0, width, height);
            graphics.setColor(Color.WHITE);
            graphics.fillOval(width / 4, height / 4, width / 2, height / 2);
        } finally {
            graphics.dispose();
        }
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "jpg", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * A small file that declares huge dimensions — a decompression bomb. One bit per pixel keeps
     * the test's own memory low, and a blank image compresses to a few kilobytes.
     */
    public static byte[] blankOneBitPngBytes(int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_BYTE_BINARY);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static byte[] gifBytes(int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_BYTE_INDEXED);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "gif", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The RIFF/WEBP signature of a WebP file. The JDK cannot decode one, real or not. */
    public static byte[] webpSignatureBytes() {
        byte[] bytes = new byte[32];
        System.arraycopy("RIFF".getBytes(java.nio.charset.StandardCharsets.US_ASCII), 0, bytes, 0, 4);
        System.arraycopy("WEBPVP8 ".getBytes(java.nio.charset.StandardCharsets.US_ASCII), 0, bytes, 8, 8);
        return bytes;
    }

    public static byte[] pngBytes(int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
