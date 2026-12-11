package io.souqly.demo;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.Random;

/**
 * Placeholder photos for the sample adverts, drawn rather than shipped, so the repository carries
 * no image files and no question of who owns them.
 *
 * <p>Only shapes and gradients: drawing text needs fonts, which the Alpine runtime image does
 * not have.
 */
final class DemoImages {

    private static final int WIDTH = 800;
    private static final int HEIGHT = 600;

    /** One hue per category, so a results page shows at a glance what each advert is. */
    private static final Map<String, Color> CATEGORY_COLOURS = Map.of(
            "cars", new Color(0x1F4E79),
            "motorcycles", new Color(0x7A2E2E),
            "apartments", new Color(0x2E6B4F),
            "mobiles", new Color(0x4B3B8F),
            "laptops", new Color(0x34495E),
            "tv-audio", new Color(0x8A5A00),
            "furniture", new Color(0x6B4F2E),
            "appliances", new Color(0x2C6E7F));

    private DemoImages() {
    }

    /** A JPEG that differs per {@code seed}, so two photos of one advert are not identical. */
    static byte[] photo(String categorySlug, int seed) {
        Color base = CATEGORY_COLOURS.getOrDefault(categorySlug, new Color(0x555555));
        Random random = new Random(seed);

        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setPaint(new GradientPaint(0, 0, base.brighter(), WIDTH, HEIGHT, base.darker()));
            g.fillRect(0, 0, WIDTH, HEIGHT);

            for (int i = 0; i < 6; i++) {
                g.setColor(new Color(255, 255, 255, 30 + random.nextInt(40)));
                int size = 120 + random.nextInt(260);
                g.fillOval(random.nextInt(WIDTH) - size / 2, random.nextInt(HEIGHT) - size / 2,
                        size, size);
            }
            g.setColor(new Color(255, 255, 255, 200));
            g.fillRoundRect(WIDTH / 2 - 140, HEIGHT / 2 - 90, 280, 180, 36, 36);
            g.setColor(base);
            g.fillRoundRect(WIDTH / 2 - 110, HEIGHT / 2 - 60, 220, 120, 24, 24);
        } finally {
            g.dispose();
        }

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "jpg", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
