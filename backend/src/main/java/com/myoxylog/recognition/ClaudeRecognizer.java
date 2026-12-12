package com.myoxylog.recognition;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.errors.AnthropicException;
import com.anthropic.models.messages.Base64ImageSource;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.JsonOutputFormat;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Recognition with Claude (default model Claude Haiku 5.5): one request with the photo, answered as
 * JSON with spo2 / pulse / pi, each null when it cannot be read. Never used in tests.
 */
class ClaudeRecognizer implements Recognizer {

    private static final String PROMPT = """
            This photo shows the screen of a fingertip pulse oximeter.
            Read the numbers it displays:
            - spo2: oxygen saturation in percent (often labelled SpO2 or %SpO2)
            - pulse: pulse rate in beats per minute (often labelled PR, BPM or ♥)
            - pi: perfusion index (often labelled PI, a small decimal number such as 3.4)
            Use null for any value that is not shown, not clearly readable, or that you are unsure
            about. Never guess or estimate a value. If the photo is not an oximeter screen, return
            null for all three.""";

    private static final JsonOutputFormat FORMAT = JsonOutputFormat.builder()
            .schema(JsonOutputFormat.Schema.builder()
                    .putAdditionalProperty("type", JsonValue.from("object"))
                    .putAdditionalProperty("properties", JsonValue.from(Map.of(
                            "spo2", nullable("integer", "SpO2 in percent, or null"),
                            "pulse", nullable("integer", "Pulse rate in bpm, or null"),
                            "pi", nullable("number", "Perfusion index, or null"))))
                    .putAdditionalProperty("required", JsonValue.from(List.of("spo2", "pulse", "pi")))
                    .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                    .build())
            .build();

    private static Map<String, Object> nullable(String type, String description) {
        return Map.of("anyOf", List.of(Map.of("type", type), Map.of("type", "null")),
                "description", description);
    }

    private final AnthropicClient client;
    private final String model;
    private final JsonMapper json = JsonMapper.builder().build();

    /** {@code apiKey} may be blank: then every recognition reports the provider as unavailable. */
    ClaudeRecognizer(String apiKey, String model) {
        this.model = model;
        this.client = apiKey == null || apiKey.isBlank()
                ? null
                : AnthropicOkHttpClient.builder()
                        .apiKey(apiKey)
                        .timeout(Duration.ofSeconds(60))
                        .maxRetries(1)
                        .build();
    }

    @Override
    public RecognitionResult recognize(byte[] jpeg) {
        if (client == null) {
            throw new RecognitionUnavailableException("ANTHROPIC_API_KEY is not set", (TokenUsage) null);
        }
        var params = MessageCreateParams.builder()
                .model(model)
                .maxTokens(4096L)
                .outputConfig(OutputConfig.builder()
                        .effort(OutputConfig.Effort.LOW)
                        .format(FORMAT)
                        .build())
                .addUserMessageOfContentBlockParams(List.of(
                        ContentBlockParam.ofImage(Base64ImageSource.builder()
                                .mediaType(Base64ImageSource.MediaType.IMAGE_JPEG)
                                .data(Base64.getEncoder().encodeToString(jpeg))
                                .build()),
                        ContentBlockParam.ofText(PROMPT)))
                .build();
        Message response;
        try {
            response = client.messages().create(params);
        } catch (AnthropicException e) {
            throw new RecognitionUnavailableException("Claude request failed: " + e.getMessage(), e);
        }
        // Recorded under the configured name (prices are keyed by it), not the dated id Claude answers with.
        var usage = new TokenUsage(model, response.usage().inputTokens(), response.usage().outputTokens());
        StopReason stop = response.stopReason().orElse(null);
        if (!StopReason.END_TURN.equals(stop)) {
            throw new RecognitionUnavailableException("Claude stopped with " + stop, usage);
        }
        String text = response.content().stream()
                .flatMap(block -> block.text().stream())
                .map(t -> t.text())
                .findFirst()
                .orElse("");
        try {
            JsonNode node = json.readTree(text);
            return new RecognitionResult(intOrNull(node.get("spo2")), intOrNull(node.get("pulse")),
                    decimalOrNull(node.get("pi")), usage);
        } catch (JacksonException e) {
            throw new RecognitionUnavailableException("Claude answer is not the expected JSON", usage);
        }
    }

    @Override
    public String model() {
        return model;
    }

    private static Integer intOrNull(JsonNode node) {
        return node == null || !node.isIntegralNumber() ? null : node.intValue();
    }

    private static BigDecimal decimalOrNull(JsonNode node) {
        return node == null || !node.isNumber() ? null : node.decimalValue();
    }
}
