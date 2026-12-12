package com.myoxylog.recognition;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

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
    private static final BigDecimal PI_MAX = new BigDecimal("30");

    private final Recognizer recognizer;
    private final RecognitionLimits limits;
    private final RecognitionRepository repository;
    private final Clock clock;
    private final String provider;

    Recognitions(Recognizer recognizer, RecognitionLimits limits, RecognitionRepository repository, Clock clock,
                 @Value("${app.recognition.provider:claude}") String provider) {
        this.recognizer = recognizer;
        this.limits = limits;
        this.repository = repository;
        this.clock = clock;
        this.provider = provider;
    }

    /**
     * Reads the photo, unless a recognition limit is reached: then the provider is not asked, nothing
     * is recorded, and the outcome says which limit.
     */
    public RecognizedVitals recognize(long accountId, long photoId, byte[] jpeg) {
        var reached = limits.reached(accountId);
        if (reached.isPresent()) {
            return RecognizedVitals.limitReached(reached.get());
        }
        RecognizedVitals result;
        TokenUsage usage;
        try {
            RecognitionResult read = recognizer.recognize(jpeg);
            usage = underConfiguredModel(read.usage());
            result = plausible(read);
        } catch (RecognitionUnavailableException e) {
            log.warn("Recognition unavailable: {}", e.getMessage());
            usage = underConfiguredModel(e.usage());
            result = RecognizedVitals.unavailable();
        } catch (RuntimeException e) {
            // Whatever went wrong, the user can still type the numbers in with the photo attached.
            log.error("Recognition failed unexpectedly", e);
            usage = null;
            result = RecognizedVitals.unavailable();
        }
        repository.insert(accountId, photoId, provider, usage, result, clock.instant());
        return result;
    }

    /** Prices are set per configured model name, so cost is always counted under that name. */
    private TokenUsage underConfiguredModel(TokenUsage usage) {
        if (usage == null) {
            return null;
        }
        if (!recognizer.model().equals(usage.model())) {
            log.debug("Provider reported model '{}' for configured model '{}'", usage.model(), recognizer.model());
        }
        return new TokenUsage(recognizer.model(), usage.inputTokens(), usage.outputTokens());
    }

    /**
     * Token usage of recognitions created at or after {@code since}, per model. Calls that never
     * reached the provider (no model) are left out. Cost limits can be computed from this.
     */
    public List<RecognitionUsage> usageSince(Instant since) {
        return repository.usageSince(since);
    }

    /**
     * Drops values no oximeter screen could show (a misread, not a judgment on the value) — the same
     * input ranges a reading accepts.
     */
    private static RecognizedVitals plausible(RecognitionResult read) {
        Integer spo2 = read.spo2() != null && read.spo2() >= 0 && read.spo2() <= 100 ? read.spo2() : null;
        Integer pulse = read.pulse() != null && read.pulse() >= 1 && read.pulse() <= 300 ? read.pulse() : null;
        BigDecimal pi = read.pi() != null && read.pi().signum() >= 0 && read.pi().compareTo(PI_MAX) <= 0
                ? read.pi().setScale(1, RoundingMode.HALF_UP) : null;
        return spo2 == null && pulse == null && pi == null
                ? RecognizedVitals.unreadable()
                : RecognizedVitals.recognized(spo2, pulse, pi);
    }

    /**
     * How many recognitions the account started since {@code since}, including ones the provider
     * could not answer (unlike the daily limit, which counts only answered ones).
     */
    public long attemptsSince(long accountId, Instant since) {
        return repository.attemptsSince(accountId, since);
    }

    /** The most recent recognition of a photo, if any. */
    public Optional<RecognizedVitals> latestFor(long photoId) {
        return repository.latestFor(photoId);
    }
}
