package com.myoxylog.recognition;

/**
 * 인식: reads the vitals shown in a photo of the oximeter screen. One implementation per AI
 * provider; which one runs is chosen by {@code app.recognition.provider}.
 */
public interface Recognizer {

    /**
     * Reads SpO2, pulse and PI from a JPEG. A value that cannot be read is null (all three null
     * means nothing could be read). Throws {@link RecognitionUnavailableException} when the provider
     * cannot be used at all (not configured, unreachable, refused).
     */
    RecognitionResult recognize(byte[] jpeg);

    /**
     * The configured model name, the one {@code app.quota.prices} is keyed by. Usage is recorded under
     * this name, whatever (possibly dated) model id the provider reports back.
     */
    String model();
}
