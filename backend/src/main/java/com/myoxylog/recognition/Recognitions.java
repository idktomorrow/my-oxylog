package com.myoxylog.recognition;

import java.time.Clock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Runs one recognition for a photo and records it (values and token usage). This is the only place
 * the provider is called, so limits on recognitions belong here, before {@link Recognizer#recognize}.
 */
@Service
public class Recognitions {

    private static final Logger log = LoggerFactory.getLogger(Recognitions.class);

    private final Recognizer recognizer;
    private final RecognitionRepository repository;
    private final Clock clock;
    private final String provider;

    Recognitions(Recognizer recognizer, RecognitionRepository repository, Clock clock,
                 @Value("${app.recognition.provider:claude}") String provider) {
        this.recognizer = recognizer;
        this.repository = repository;
        this.clock = clock;
        this.provider = provider;
    }

    public RecognizedVitals recognize(long accountId, long photoId, byte[] jpeg) {
        RecognizedVitals result;
        TokenUsage usage;
        try {
            RecognitionResult read = recognizer.recognize(jpeg);
            usage = read.usage();
            result = read.readNothing()
                    ? RecognizedVitals.unreadable()
                    : RecognizedVitals.recognized(read.spo2(), read.pulse(), read.pi());
        } catch (RecognitionUnavailableException e) {
            log.warn("Recognition unavailable: {}", e.getMessage());
            usage = e.usage();
            result = RecognizedVitals.unavailable();
        }
        repository.insert(accountId, photoId, provider, usage, result, clock.instant());
        return result;
    }
}
