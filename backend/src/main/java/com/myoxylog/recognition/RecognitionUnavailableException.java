package com.myoxylog.recognition;

/**
 * The provider could not be used for this photo (no API key, network error, refusal...). Carries
 * the token usage when the provider answered and still billed the call, otherwise null.
 */
public class RecognitionUnavailableException extends RuntimeException {

    private final TokenUsage usage;

    public RecognitionUnavailableException(String message, TokenUsage usage) {
        super(message);
        this.usage = usage;
    }

    public RecognitionUnavailableException(String message, Throwable cause) {
        super(message, cause);
        this.usage = null;
    }

    public TokenUsage usage() {
        return usage;
    }
}
