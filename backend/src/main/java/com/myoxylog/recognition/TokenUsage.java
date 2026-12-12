package com.myoxylog.recognition;

/** Tokens one recognition used, as the provider reported them. Cost is computed from these. */
public record TokenUsage(String model, long inputTokens, long outputTokens) {}
