package com.myoxylog.photo;

import java.math.BigDecimal;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.myoxylog.recognition.RecognizedVitals;
import com.myoxylog.recognition.Recognitions;

/** Lets a new reading take an uploaded photo, together with what the AI read from it. */
@Service
public class PhotoAttachments {

    private final PhotoRepository photos;
    private final Recognitions recognitions;

    PhotoAttachments(PhotoRepository photos, Recognitions recognitions) {
        this.photos = photos;
        this.recognitions = recognitions;
    }

    /** Recognized values are null when recognition read nothing or did not run. */
    public record Attachment(long photoId, Integer recognizedSpo2, Integer recognizedPulse, BigDecimal recognizedPi) {}

    /**
     * The photo and its recognized vitals if the account owns it and no reading uses it yet;
     * otherwise empty.
     */
    public Optional<Attachment> forNewReading(long accountId, long photoId) {
        return photos.findOwned(accountId, photoId)
                .filter(p -> !photos.isAttached(p.id()))
                .map(p -> {
                    RecognizedVitals v = recognitions.latestFor(p.id())
                            .filter(r -> r.outcome() == RecognizedVitals.Outcome.RECOGNIZED)
                            .orElse(null);
                    return v == null
                            ? new Attachment(p.id(), null, null, null)
                            : new Attachment(p.id(), v.spo2(), v.pulse(), v.pi());
                });
    }
}
