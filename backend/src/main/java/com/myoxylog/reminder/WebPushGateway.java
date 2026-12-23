package com.myoxylog.reminder;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import tools.jackson.databind.json.JsonMapper;

/** Sends an encrypted notification to the phone's push service (Google's for Chrome on Android). */
@Component
class WebPushGateway implements PushGateway {

    private static final Logger log = LoggerFactory.getLogger(WebPushGateway.class);
    private static final Base64.Decoder B64 = Base64.getUrlDecoder();

    private final PushServerKeys keys;
    private final JsonMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    WebPushGateway(PushServerKeys keys, JsonMapper json) {
        this.keys = keys;
        this.json = json;
    }

    record Message(String title, String body) {}

    @Override
    public Result send(PushSubscription to, String title, String body) {
        try {
            URI endpoint = URI.create(to.endpoint());
            byte[] payload = json.writeValueAsString(new Message(title, body)).getBytes(StandardCharsets.UTF_8);
            byte[] encrypted = WebPushCrypto.encrypt(payload, B64.decode(to.p256dh()), B64.decode(to.auth()));
            var request = HttpRequest.newBuilder(endpoint)
                    .timeout(Duration.ofSeconds(20))
                    .header("Authorization", keys.authorization(endpoint.getScheme() + "://" + endpoint.getAuthority()))
                    .header("Content-Encoding", "aes128gcm")
                    .header("Content-Type", "application/octet-stream")
                    .header("TTL", "3600") // a reminder more than an hour late is no use
                    .header("Urgency", "high")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(encrypted))
                    .build();
            int status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status == 404 || status == 410) return Result.GONE;
            if (status >= 200 && status < 300) return Result.SENT;
            log.warn("Push service answered {} for subscription {}", status, to.id());
            return Result.FAILED;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Result.FAILED;
        } catch (Exception e) {
            log.warn("Could not send a reminder to subscription {}: {}", to.id(), e.toString());
            return Result.FAILED;
        }
    }
}
