package com.myoxylog.photo;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;

import org.springframework.stereotype.Component;

import com.drew.imaging.ImageMetadataReader;
import com.drew.imaging.ImageProcessingException;
import com.drew.metadata.MetadataException;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.ExifIFD0Directory;
import com.drew.metadata.exif.ExifSubIFDDirectory;
import com.myoxylog.config.ClockConfig;

/**
 * Turns an uploaded photo into the two stored sizes (ADR-0005): a compressed verification image
 * (about 100–200KB) and a thumbnail. The picture is first turned the way the phone was held
 * (EXIF orientation), then re-encoded from pixels only, so no EXIF (location, camera...) survives.
 *
 * <p>Memory: phone photos can be 50 MP. They are never decoded at full size: the decoder skips
 * pixels (source subsampling) so the picture comes out at most about twice the stored size.
 */
@Component
class PhotoImages {

    static final int IMAGE_MAX_EDGE = 1600;
    static final int IMAGE_MAX_BYTES = 200 * 1024;
    static final int THUMBNAIL_MAX_EDGE = 320;
    /** Refuse pictures bigger than this before decoding them, to keep memory use bounded. */
    private static final long MAX_PIXELS = 60_000_000L;
    private static final float[] QUALITIES = {0.82f, 0.75f, 0.68f, 0.6f, 0.5f};

    private static final String NOT_A_PHOTO = "이 파일은 사진으로 열 수 없어요. 다른 사진으로 해 주세요.";

    /** {@code capturedAt}: when the camera says the photo was taken (EXIF), or null when it does not say. */
    record Processed(byte[] image, byte[] thumbnail, Instant capturedAt) {}

    Processed process(byte[] upload) {
        BufferedImage decoded = decode(upload);
        Exif exif = exifOf(upload);
        BufferedImage upright = applyOrientation(toRgb(decoded), exif.orientation());
        return new Processed(compressedImage(upright), jpeg(scaleDown(upright, THUMBNAIL_MAX_EDGE), 0.75f),
                exif.capturedAt());
    }

    private static BufferedImage decode(byte[] bytes) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = in == null ? null : ImageIO.getImageReaders(in);
            if (readers == null || !readers.hasNext()) {
                throw new InvalidPhotoException(NOT_A_PHOTO);
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                if ((long) width * height > MAX_PIXELS) {
                    throw new InvalidPhotoException("사진이 너무 커요. 다른 사진으로 해 주세요.");
                }
                // Keep every n-th pixel so the long edge is still at least 2 × IMAGE_MAX_EDGE (the
                // smooth scale-down after that keeps digits sharp), never the whole picture.
                int step = Math.max(1, Math.max(width, height) / (2 * IMAGE_MAX_EDGE));
                ImageReadParam param = reader.getDefaultReadParam();
                param.setSourceSubsampling(step, step, 0, 0);
                return reader.read(0, param);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof InvalidPhotoException invalid) {
                throw invalid;
            }
            throw new InvalidPhotoException(NOT_A_PHOTO);
        }
    }

    /** What is read from the EXIF before it is thrown away. */
    private record Exif(int orientation, Instant capturedAt) {}

    private static final DateTimeFormatter EXIF_DATE_TIME = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss");

    /**
     * EXIF orientation 1–8 (1 = as stored, also when there is none), and DateTimeOriginal with its
     * OffsetTimeOriginal. Phones write the local time; without an offset it is taken as Korean time.
     */
    private static Exif exifOf(byte[] bytes) {
        Metadata metadata;
        try {
            metadata = ImageMetadataReader.readMetadata(new ByteArrayInputStream(bytes));
        } catch (ImageProcessingException | IOException | RuntimeException e) {
            return new Exif(1, null); // No readable metadata: keep the picture as stored.
        }
        int orientation = 1;
        try {
            var ifd0 = metadata.getFirstDirectoryOfType(ExifIFD0Directory.class);
            if (ifd0 != null && ifd0.containsTag(ExifIFD0Directory.TAG_ORIENTATION)) {
                orientation = ifd0.getInt(ExifIFD0Directory.TAG_ORIENTATION);
            }
        } catch (MetadataException | RuntimeException e) {
            // keep 1
        }
        return new Exif(orientation, capturedAt(metadata.getFirstDirectoryOfType(ExifSubIFDDirectory.class)));
    }

    private static Instant capturedAt(ExifSubIFDDirectory exif) {
        if (exif == null) {
            return null;
        }
        String dateTime = exif.getString(ExifSubIFDDirectory.TAG_DATETIME_ORIGINAL);
        if (dateTime == null) {
            return null;
        }
        try {
            LocalDateTime local = LocalDateTime.parse(dateTime.trim(), EXIF_DATE_TIME);
            String offset = exif.getString(ExifSubIFDDirectory.TAG_TIME_ZONE_ORIGINAL);
            ZoneId zone = offset == null || offset.isBlank() ? ClockConfig.KOREA : ZoneOffset.of(offset.trim());
            return local.atZone(zone).toInstant();
        } catch (DateTimeException e) {
            return null; // "0000:00:00 00:00:00" and other unusable values
        }
    }

    /** Rotates/flips so the picture looks the way it did on the phone's screen. */
    private static BufferedImage applyOrientation(BufferedImage src, int orientation) {
        if (orientation < 2 || orientation > 8) {
            return src;
        }
        int w = src.getWidth(), h = src.getHeight();
        boolean swap = orientation >= 5;
        var t = new AffineTransform();
        switch (orientation) {
            case 2 -> { t.translate(w, 0); t.scale(-1, 1); }
            case 3 -> { t.translate(w, h); t.rotate(Math.PI); }
            case 4 -> { t.translate(0, h); t.scale(1, -1); }
            case 5 -> { t.rotate(Math.PI / 2); t.scale(1, -1); }
            case 6 -> { t.translate(h, 0); t.rotate(Math.PI / 2); }
            case 7 -> { t.scale(-1, 1); t.translate(-h, 0); t.translate(0, w); t.rotate(3 * Math.PI / 2); }
            case 8 -> { t.translate(0, w); t.rotate(3 * Math.PI / 2); }
            default -> { }
        }
        var out = new BufferedImage(swap ? h : w, swap ? w : h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(src, t, null);
        g.dispose();
        return out;
    }

    private static BufferedImage toRgb(BufferedImage src) {
        if (src.getType() == BufferedImage.TYPE_INT_RGB) {
            return src;
        }
        var out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, out.getWidth(), out.getHeight());
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return out;
    }

    /** Largest of the tries that fits in IMAGE_MAX_BYTES; shrinks the picture if no quality fits. */
    private static byte[] compressedImage(BufferedImage upright) {
        int edge = IMAGE_MAX_EDGE;
        while (true) {
            BufferedImage scaled = scaleDown(upright, edge);
            for (float quality : QUALITIES) {
                byte[] bytes = jpeg(scaled, quality);
                if (bytes.length <= IMAGE_MAX_BYTES) {
                    return bytes;
                }
            }
            edge = edge * 3 / 4;
        }
    }

    /** Scales so the longer edge is at most maxEdge, halving step by step to keep digits sharp. */
    private static BufferedImage scaleDown(BufferedImage src, int maxEdge) {
        BufferedImage current = src;
        while (true) {
            int w = current.getWidth(), h = current.getHeight();
            int longEdge = Math.max(w, h);
            if (longEdge <= maxEdge) {
                return current;
            }
            double factor = Math.max(0.5, (double) maxEdge / longEdge);
            int nw = Math.max(1, (int) Math.round(w * factor));
            int nh = Math.max(1, (int) Math.round(h * factor));
            var next = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = next.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(current, 0, 0, nw, nh, null);
            g.dispose();
            current = next;
        }
    }

    /** Baseline JPEG with no metadata other than the JFIF header. */
    private static byte[] jpeg(BufferedImage image, float quality) {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        var out = new ByteArrayOutputStream();
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(ios);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(quality);
            writer.write(null, new IIOImage(image, null, null), param);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }
}
