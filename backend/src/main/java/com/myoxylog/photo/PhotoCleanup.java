package com.myoxylog.photo;

import java.time.Clock;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Removes photos that were uploaded but never saved as part of a reading, once they are older than
 * app.photo.unconfirmed-retention (default a day). Photos whose reading was deleted go the same way.
 */
@Component
class PhotoCleanup {

    private static final Logger log = LoggerFactory.getLogger(PhotoCleanup.class);

    private final PhotoRepository photos;
    private final PhotoStorage storage;
    private final PhotoProperties properties;
    private final Clock clock;

    PhotoCleanup(PhotoRepository photos, PhotoStorage storage, PhotoProperties properties, Clock clock) {
        this.photos = photos;
        this.storage = storage;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(initialDelayString = "PT10M", fixedDelayString = "PT1H")
    void removeUnconfirmed() {
        Instant cutoff = clock.instant().minus(properties.unconfirmedRetention());
        int removed = 0;
        for (Photo photo : photos.findUnattachedBefore(cutoff)) {
            if (photos.deleteIfUnattached(photo.id())) {
                storage.delete(photo.imagePath());
                storage.delete(photo.thumbnailPath());
                removed++;
            }
        }
        if (removed > 0) {
            log.info("Removed {} photo(s) that were never saved as a reading", removed);
        }
    }
}
