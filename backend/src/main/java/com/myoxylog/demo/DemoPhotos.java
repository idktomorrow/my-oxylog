package com.myoxylog.demo;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

import javax.imageio.ImageIO;

/**
 * Draws a made-up picture of an oximeter screen showing the given numbers, for the demo account.
 * Nothing here is a real photo. Digits are drawn as seven segments (no fonts needed on the server),
 * and yellow-black stripes across the top mark it as a sample.
 */
final class DemoPhotos {

    private static final int WIDTH = 640;
    private static final int HEIGHT = 480;

    //  segments: a (top), b (top right), c (bottom right), d (bottom), e (bottom left), f (top left), g (middle)
    private static final String[] SEGMENTS = {
            "abcdef", "bc", "abdeg", "abcdg", "bcfg", "acdfg", "acdefg", "abc", "abcdefg", "abcdfg"};

    private DemoPhotos() {}

    static byte[] oximeterScreen(int spo2, int pulse) {
        var image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        // table, device body, screen
        g.setColor(new Color(214, 204, 188));
        g.fillRect(0, 0, WIDTH, HEIGHT);
        g.setColor(new Color(235, 238, 242));
        g.fillRoundRect(60, 50, 520, 400, 80, 80);
        g.setColor(new Color(12, 14, 20));
        g.fillRoundRect(110, 110, 420, 280, 30, 30);
        sampleStripes(g);
        drawNumber(g, spo2, 150, 140, 52, new Color(70, 220, 255));  // SpO2, big
        drawNumber(g, pulse, 330, 270, 34, new Color(255, 214, 60)); // pulse, smaller
        // a little pulse bar, like a real screen
        g.setColor(new Color(80, 255, 120));
        g.fillRect(150, 300, 18, 60);
        g.dispose();
        return jpeg(image);
    }

    private static void sampleStripes(Graphics2D g) {
        g.setColor(new Color(255, 205, 0));
        g.fillRect(0, 0, WIDTH, 30);
        g.setColor(Color.BLACK);
        g.setStroke(new BasicStroke(12));
        for (int x = -30; x < WIDTH + 30; x += 40) {
            g.drawLine(x, 30, x + 30, 0);
        }
    }

    /** Right-aligned number whose rightmost digit ends at x + 3 * digitWidth. */
    private static void drawNumber(Graphics2D g, int value, int x, int y, int size, Color color) {
        String digits = Integer.toString(value);
        int digitWidth = size + size / 2;
        int start = x + (3 - digits.length()) * digitWidth;
        g.setColor(color);
        for (int i = 0; i < digits.length(); i++) {
            drawDigit(g, digits.charAt(i) - '0', start + i * digitWidth, y, size);
        }
    }

    private static void drawDigit(Graphics2D g, int digit, int x, int y, int size) {
        int t = Math.max(4, size / 5); // stroke thickness
        String on = SEGMENTS[digit];
        if (on.indexOf('a') >= 0) g.fillRect(x + t, y, size, t);
        if (on.indexOf('b') >= 0) g.fillRect(x + size + t, y + t, t, size);
        if (on.indexOf('c') >= 0) g.fillRect(x + size + t, y + size + 2 * t, t, size);
        if (on.indexOf('d') >= 0) g.fillRect(x + t, y + 2 * size + 2 * t, size, t);
        if (on.indexOf('e') >= 0) g.fillRect(x, y + size + 2 * t, t, size);
        if (on.indexOf('f') >= 0) g.fillRect(x, y + t, t, size);
        if (on.indexOf('g') >= 0) g.fillRect(x + t, y + size + t, size, t);
    }

    private static byte[] jpeg(BufferedImage image) {
        try {
            var out = new ByteArrayOutputStream();
            ImageIO.write(image, "jpg", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
