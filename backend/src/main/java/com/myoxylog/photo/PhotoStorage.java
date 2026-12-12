package com.myoxylog.photo;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Photo files on disk under app.photo.dir. Paths given out and taken in are relative to it. */
@Component
class PhotoStorage {

    private static final Logger log = LoggerFactory.getLogger(PhotoStorage.class);

    private final Path root;

    PhotoStorage(PhotoProperties properties) {
        this.root = properties.dir().toAbsolutePath().normalize();
    }

    record StoredFiles(String imagePath, String thumbnailPath) {}

    /** Writes both sizes under {accountId}/ with random names that reveal nothing. */
    StoredFiles write(long accountId, byte[] image, byte[] thumbnail) {
        String name = UUID.randomUUID().toString();
        String imagePath = accountId + "/" + name + ".jpg";
        String thumbnailPath = accountId + "/" + name + "-thumb.jpg";
        try {
            Files.createDirectories(resolve(imagePath).getParent());
            Files.write(resolve(imagePath), image);
            Files.write(resolve(thumbnailPath), thumbnail);
        } catch (IOException e) {
            delete(imagePath);
            delete(thumbnailPath);
            throw new UncheckedIOException(e);
        }
        return new StoredFiles(imagePath, thumbnailPath);
    }

    byte[] read(String relativePath) {
        try {
            return Files.readAllBytes(resolve(relativePath));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    void delete(String relativePath) {
        try {
            Files.deleteIfExists(resolve(relativePath));
        } catch (IOException e) {
            log.warn("Could not delete photo file {}", relativePath, e);
        }
    }

    private Path resolve(String relativePath) {
        Path path = root.resolve(relativePath).normalize();
        if (!path.startsWith(root)) {
            throw new IllegalArgumentException("photo path outside the photo folder");
        }
        return path;
    }
}
