package com.myoxylog.recognition;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Picks the recognition provider from {@code app.recognition.provider}. To add another provider
 * (e.g. OpenAI), implement {@link Recognizer} and add a bean here for its value. Tests use
 * {@code fake}, which creates no provider here (the tests supply their own).
 */
@Configuration(proxyBeanMethods = false)
class RecognitionConfig {

    @Bean
    @ConditionalOnProperty(name = "app.recognition.provider", havingValue = "claude", matchIfMissing = true)
    Recognizer claudeRecognizer(@Value("${app.recognition.claude.api-key:}") String apiKey,
                                @Value("${app.recognition.claude.model:claude-haiku-5-5}") String model) {
        return new ClaudeRecognizer(apiKey, model);
    }
}
