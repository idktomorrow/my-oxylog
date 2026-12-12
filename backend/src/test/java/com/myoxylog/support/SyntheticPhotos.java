package com.myoxylog.support;

import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Random;

import javax.imageio.ImageIO;

/**
 * Generates fake "oximeter screen" photos for tests. Nothing here is a real measurement photo.
 */
public final class SyntheticPhotos {

    private SyntheticPhotos() {}

    /**
     * A JPEG of the given size: dark screen, big digits and some noise so it does not compress to
     * nothing. The left half is red and the right half is blue, so a test can tell if it was rotated.
     */
    public static byte[] jpeg(int width, int height) {
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setPaint(new GradientPaint(0, 0, new Color(20, 20, 30), width, height, new Color(60, 60, 80)));
        g.fillRect(0, 0, width, height);
        g.setColor(new Color(220, 30, 30));
        g.fillRect(0, 0, width / 2, height / 8);
        g.setColor(new Color(30, 30, 220));
        g.fillRect(width / 2, 0, width - width / 2, height / 8);
        g.setColor(new Color(80, 255, 120));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, Math.max(12, height / 5)));
        g.drawString("95  72", width / 10, height / 2);
        g.dispose();
        var random = new Random(42);
        for (int i = 0; i < width * height / 20; i++) {
            int x = random.nextInt(width), y = random.nextInt(height);
            image.setRGB(x, y, random.nextInt(0xFFFFFF));
        }
        return encode(image);
    }

    /**
     * A big, smooth JPEG like a modern phone camera takes (e.g. 8000×6000 = 48 MP) that stays small
     * as a file. Same red/blue strip along the top as {@link #jpeg}.
     */
    public static byte[] bigJpeg(int width, int height) {
        var image = new BufferedImage(width, height, BufferedImage.TYPE_3BYTE_BGR);
        Graphics2D g = image.createGraphics();
        g.setPaint(new GradientPaint(0, 0, new Color(20, 20, 30), width, height, new Color(60, 60, 80)));
        g.fillRect(0, 0, width, height);
        g.setColor(new Color(220, 30, 30));
        g.fillRect(0, 0, width / 2, height / 8);
        g.setColor(new Color(30, 30, 220));
        g.fillRect(width / 2, 0, width - width / 2, height / 8);
        g.dispose();
        return encode(image);
    }

    public static BufferedImage decode(byte[] bytes) {
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
            if (image == null) {
                throw new AssertionError("not an image ImageIO can read");
            }
            return image;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Inserts an EXIF (APP1) segment right after the JPEG start marker, with a camera make, the
     * given orientation (1 = upright, 6 = phone held upright: rotate 90° clockwise to view) and a
     * fake GPS position, like a phone camera would write.
     */
    public static byte[] withExif(byte[] jpeg, int orientation) {
        return withExif(jpeg, orientation, null, null);
    }

    /**
     * Like {@link #withExif(byte[], int)}, plus when the photo was taken as a phone writes it:
     * {@code dateTimeOriginal} like "2026:01:14 21:30:00" (local time of the phone) and, if not null,
     * {@code offsetTimeOriginal} like "+09:00".
     */
    public static byte[] withExif(byte[] jpeg, int orientation, String dateTimeOriginal, String offsetTimeOriginal) {
        byte[] app1 = exifSegment(orientation, dateTimeOriginal, offsetTimeOriginal);
        var out = new ByteArrayOutputStream();
        out.write(jpeg, 0, 2); // SOI
        out.writeBytes(app1);
        out.write(jpeg, 2, jpeg.length - 2);
        return out.toByteArray();
    }

    /** True if the bytes contain an EXIF segment or the camera make / GPS text written above. */
    public static boolean containsExif(byte[] bytes) {
        String latin = new String(bytes, StandardCharsets.ISO_8859_1);
        return latin.contains("Exif\0\0") || latin.contains("SyntheticCam");
    }

    private static byte[] exifSegment(int orientation, String dateTimeOriginal, String offsetTimeOriginal) {
        // TIFF, big-endian. IFD0: Make, Orientation, [Exif IFD pointer], GPS IFD pointer.
        // Exif IFD: DateTimeOriginal, [OffsetTimeOriginal]. GPS IFD: latitude ref.
        byte[] make = "SyntheticCam\0".getBytes(StandardCharsets.US_ASCII);
        byte[] date = dateTimeOriginal == null ? null : (dateTimeOriginal + "\0").getBytes(StandardCharsets.US_ASCII);
        byte[] offset = offsetTimeOriginal == null ? null : (offsetTimeOriginal + "\0").getBytes(StandardCharsets.US_ASCII);
        int ifd0Offset = 8;
        int ifd0Entries = date == null ? 3 : 4;
        int ifd0Size = 2 + ifd0Entries * 12 + 4;
        int makeOffset = ifd0Offset + ifd0Size;
        int exifOffset = makeOffset + make.length;
        int exifEntries = date == null ? 0 : offset == null ? 1 : 2;
        int exifSize = date == null ? 0 : 2 + exifEntries * 12 + 4;
        int dateOffset = exifOffset + exifSize;
        int offsetOffset = dateOffset + (date == null ? 0 : date.length);
        int gpsOffset = offsetOffset + (offset == null ? 0 : offset.length);
        int gpsSize = 2 + 12 + 4;
        var tiff = ByteBuffer.allocate(gpsOffset + gpsSize);
        tiff.put((byte) 'M').put((byte) 'M').putShort((short) 42).putInt(ifd0Offset);
        tiff.putShort((short) ifd0Entries);
        tiff.putShort((short) 0x010F).putShort((short) 2).putInt(make.length).putInt(makeOffset); // Make
        tiff.putShort((short) 0x0112).putShort((short) 3).putInt(1)
                .putShort((short) orientation).putShort((short) 0);                              // Orientation
        if (date != null) {
            tiff.putShort((short) 0x8769).putShort((short) 4).putInt(1).putInt(exifOffset);       // Exif IFD
        }
        tiff.putShort((short) 0x8825).putShort((short) 4).putInt(1).putInt(gpsOffset);            // GPS IFD
        tiff.putInt(0);
        tiff.put(make);
        if (date != null) {
            tiff.putShort((short) exifEntries);
            tiff.putShort((short) 0x9003).putShort((short) 2).putInt(date.length).putInt(dateOffset); // DateTimeOriginal
            if (offset != null) {
                tiff.putShort((short) 0x9011).putShort((short) 2).putInt(offset.length).putInt(offsetOffset); // OffsetTimeOriginal
            }
            tiff.putInt(0);
            tiff.put(date);
            if (offset != null) {
                tiff.put(offset);
            }
        }
        tiff.putShort((short) 1);
        tiff.putShort((short) 0x0001).putShort((short) 2).putInt(2)
                .put((byte) 'N').put((byte) 0).putShort((short) 0);                              // GPSLatitudeRef
        tiff.putInt(0);

        byte[] header = "Exif\0\0".getBytes(StandardCharsets.US_ASCII);
        int length = 2 + header.length + tiff.capacity();
        var segment = ByteBuffer.allocate(2 + length);
        segment.put((byte) 0xFF).put((byte) 0xE1).putShort((short) length).put(header).put(tiff.array());
        return segment.array();
    }

    private static byte[] encode(BufferedImage image) {
        try {
            var out = new ByteArrayOutputStream();
            ImageIO.write(image, "jpg", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
