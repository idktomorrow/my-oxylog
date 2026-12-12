package com.myoxylog.recognition;

import java.math.BigDecimal;

/**
 * Outcome of one recognition. {@code RECOGNIZED} means at least one value was read (others may be
 * null); {@code UNREADABLE} means nothing could be read; {@code UNAVAILABLE} means the provider
 * could not be used.
 */
public record RecognizedVitals(Outcome outcome, Integer spo2, Integer pulse, BigDecimal pi) {

    public enum Outcome { RECOGNIZED, UNREADABLE, UNAVAILABLE }

    static RecognizedVitals recognized(Integer spo2, Integer pulse, BigDecimal pi) {
        return new RecognizedVitals(Outcome.RECOGNIZED, spo2, pulse, pi);
    }

    static RecognizedVitals unreadable() {
        return new RecognizedVitals(Outcome.UNREADABLE, null, null, null);
    }

    static RecognizedVitals unavailable() {
        return new RecognizedVitals(Outcome.UNAVAILABLE, null, null, null);
    }
}
