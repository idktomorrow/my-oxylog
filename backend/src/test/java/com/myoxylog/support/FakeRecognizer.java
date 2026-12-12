package com.myoxylog.support;

import java.math.BigDecimal;

import com.myoxylog.recognition.RecognitionResult;
import com.myoxylog.recognition.RecognitionUnavailableException;
import com.myoxylog.recognition.Recognizer;
import com.myoxylog.recognition.TokenUsage;

/**
 * Stands in for the real AI in tests, so tests never call a paid API. Each test sets what the next
 * recognitions return: values (some may be null), nothing readable, or the provider being down.
 */
public final class FakeRecognizer implements Recognizer {

    public static final String MODEL = "fake-model";

    private volatile Behavior behavior;

    public FakeRecognizer() {
        reset();
    }

    public void reset() {
        behavior = jpeg -> new RecognitionResult(95, 72, new BigDecimal("3.4"), new TokenUsage(MODEL, 1500, 40));
    }

    /** Next recognitions read these values; pass null for a value the AI could not read. */
    public void reads(Integer spo2, Integer pulse, BigDecimal pi) {
        behavior = jpeg -> new RecognitionResult(spo2, pulse, pi, new TokenUsage(MODEL, 1500, 40));
    }

    /** Next recognitions read nothing at all from the photo. */
    public void readsNothing() {
        reads(null, null, null);
    }

    /** Next recognitions fail because the provider cannot be reached. */
    public void isDown() {
        behavior = jpeg -> {
            throw new RecognitionUnavailableException("synthetic outage", (TokenUsage) null);
        };
    }

    @Override
    public RecognitionResult recognize(byte[] jpeg) {
        return behavior.recognize(jpeg);
    }

    @FunctionalInterface
    private interface Behavior {
        RecognitionResult recognize(byte[] jpeg);
    }
}
