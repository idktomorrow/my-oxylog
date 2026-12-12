package com.myoxylog.photo;

import java.time.Clock;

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

    record Uploaded(long photoId, RecognizedVitals recognized) {}

    Uploaded upload(long accountId, byte[] upload) {
        var processed = images.process(upload);
        var files = storage.write(accountId, processed.image(), processed.thumbnail());
        long photoId = photos.insert(accountId, files.imagePath(), files.thumbnailPath(), clock.instant());
        // The AI sees the compressed, EXIF-free image, never the original upload.
        return new Uploaded(photoId, recognitions.recognize(accountId, photoId, processed.image()));
    }
}
