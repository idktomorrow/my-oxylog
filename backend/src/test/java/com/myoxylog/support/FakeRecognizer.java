package com.myoxylog.support;

import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicInteger;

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
    private volatile String reportedModel;
    private volatile long inputTokens;
    private volatile long outputTokens;
    private final AtomicInteger calls = new AtomicInteger();

    public FakeRecognizer() {
        reset();
    }

    public void reset() {
        inputTokens = 1500;
        outputTokens = 40;
        calls.set(0);
        reportedModel = MODEL;
        reads(95, 72, new BigDecimal("3.4"));
    }

    /** Next recognitions report this token usage (what cost is computed from). */
    public void usesTokens(long input, long output) {
        inputTokens = input;
        outputTokens = output;
    }

    /** Next recognitions report this model id in their usage, like a provider answering with a dated id. */
    public void reportsModel(String model) {
        reportedModel = model;
    }

    /** How many times the AI was asked to read a photo since the test began. */
    public int calls() {
        return calls.get();
    }

    /** Next recognitions read these values; pass null for a value the AI could not read. */
    public void reads(Integer spo2, Integer pulse, BigDecimal pi) {
        behavior = jpeg -> new RecognitionResult(spo2, pulse, pi, new TokenUsage(reportedModel, inputTokens, outputTokens));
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
    public String model() {
        return MODEL;
    }

    @Override
    public RecognitionResult recognize(byte[] jpeg) {
        calls.incrementAndGet();
        return behavior.recognize(jpeg);
    }

    @FunctionalInterface
    private interface Behavior {
        RecognitionResult recognize(byte[] jpeg);
    }
}
