package com.myoxylog.recognition;

/** Recognitions that reached the provider in some period, per model, with the tokens they used. */
public record RecognitionUsage(String model, long recognitions, long inputTokens, long outputTokens) {}
