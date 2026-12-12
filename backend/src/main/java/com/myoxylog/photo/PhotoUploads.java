package com.myoxylog.photo;

import java.time.Clock;
import java.time.Instant;

import org.springframework.stereotype.Service;

import com.myoxylog.recognition.RecognizedVitals;
import com.myoxylog.recognition.Recognitions;

/** Upload → compress and strip EXIF → store → recognize. Nothing becomes a reading here. */
@Service
class PhotoUploads {

    private final PhotoImages images;
    private final PhotoStorage storage;
    private final PhotoRepository photos;
    private final Recognitions recognitions;
    private final Clock clock;

    PhotoUploads(PhotoImages images, PhotoStorage storage, PhotoRepository photos, Recognitions recognitions,
                 Clock clock) {
        this.images = images;
        this.storage = storage;
        this.photos = photos;
        this.recognitions = recognitions;
        this.clock = clock;
    }

    /** {@code capturedAt}: when the photo was taken per its EXIF; null when unknown or in the future. */
    record Uploaded(long photoId, RecognizedVitals recognized, Instant capturedAt) {}

    Uploaded upload(long accountId, byte[] upload) {
        var processed = images.process(upload);
        var files = storage.write(accountId, processed.image(), processed.thumbnail());
        long photoId = photos.insert(accountId, files.imagePath(), files.thumbnailPath(), clock.instant());
        // The AI sees the compressed, EXIF-free image, never the original upload.
        Instant capturedAt = processed.capturedAt();
        if (capturedAt != null && capturedAt.isAfter(clock.instant())) {
            capturedAt = null; // the phone's clock is wrong; never offer a time that has not come yet
        }
        return new Uploaded(photoId, recognitions.recognize(accountId, photoId, processed.image()), capturedAt);
    }
}
