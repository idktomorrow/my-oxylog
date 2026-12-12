package com.myoxylog.photo;

import java.time.Clock;

import org.springframework.stereotype.Service;

/**
 * Stores photos without recognizing them, and removes all photos of an account. Used to fill and
 * reset the demo account (체험 계정) with generated pictures.
 */
@Service
public class StoredPhotos {

    private final PhotoImages images;
    private final PhotoStorage storage;
    private final PhotoRepository photos;
    private final Clock clock;

    StoredPhotos(PhotoImages images, PhotoStorage storage, PhotoRepository photos, Clock clock) {
        this.images = images;
        this.storage = storage;
        this.photos = photos;
        this.clock = clock;
    }

    /** Compresses and stores the picture like an upload (both sizes) and returns the photo id. */
    public long store(long accountId, byte[] picture) {
        var processed = images.process(picture);
        var files = storage.write(accountId, processed.image(), processed.thumbnail());
        return photos.insert(accountId, files.imagePath(), files.thumbnailPath(), clock.instant());
    }

    /** How many photos the account has stored, attached to a reading or not. */
    public long countOf(long accountId) {
        return photos.countOf(accountId);
    }

    /** Deletes every photo of the account, files included. Readings that had one keep their values. */
    public void deleteAllOf(long accountId) {
        for (Photo photo : photos.deleteAllOf(accountId)) {
            storage.delete(photo.imagePath());
            storage.delete(photo.thumbnailPath());
        }
    }
}
