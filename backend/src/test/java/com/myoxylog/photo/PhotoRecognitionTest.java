package com.myoxylog.photo;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.util.LinkedMultiValueMap;

import com.myoxylog.support.IntegrationTest;
import com.myoxylog.support.SyntheticPhotos;

/**
 * Photo → recognition → confirm → reading. The AI is a fake; photos are generated. All synthetic.
 */
class PhotoRecognitionTest extends IntegrationTest {

    // DEFAULT_NOW is 2026-01-15T00:00Z = 2026-01-15 09:00 in Korea.

    @Test
    void recognizedVitalsAreShownAndConfirmedValuesAreSavedBesideThem() {
        String session = loginAsAdmin();

        var uploaded = uploadOk(session, SyntheticPhotos.jpeg(1200, 900));

        assertThat(uploaded.status()).isEqualTo("RECOGNIZED");
        assertThat(uploaded.spo2()).isEqualTo(95);
        assertThat(uploaded.pulse()).isEqualTo(72);
        assertThat(uploaded.pi()).isEqualByComparingTo("3.4");

        var body = reading("2026-01-15T08:55:00+09:00", 96, 72, 3.4);
        body.put("photoId", uploaded.photoId());
        confirm(session, body).expectStatus().isCreated();

        today(session)
                .expectBody()
                .jsonPath("$.length()").isEqualTo(1)
                .jsonPath("$[0].spo2").isEqualTo(96)
                .jsonPath("$[0].recognizedSpo2").isEqualTo(95)
                .jsonPath("$[0].recognizedPulse").isEqualTo(72)
                .jsonPath("$[0].recognizedPi").isEqualTo(3.4)
                .jsonPath("$[0].photoId").isEqualTo((int) uploaded.photoId());
    }

    // ---- helpers ----

    record Uploaded(long photoId, String status, Integer spo2, Integer pulse, BigDecimal pi, String message) {}

    Uploaded uploadOk(String session, byte[] jpeg) {
        return upload(session, jpeg)
                .expectStatus().isCreated()
                .expectBody(Uploaded.class)
                .returnResult().getResponseBody();
    }

    RestTestClient.ResponseSpec upload(String session, byte[] jpeg) {
        var parts = new LinkedMultiValueMap<String, Object>();
        parts.add("photo", new ByteArrayResource(jpeg) {
            @Override
            public String getFilename() {
                return "synthetic.jpg";
            }
        });
        return http.post().uri("/api/photos")
                .cookie(SESSION_COOKIE, session)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(parts)
                .exchange();
    }

    static Map<String, Object> reading(String measuredAt, Integer spo2, Integer pulse, Double pi) {
        var body = new LinkedHashMap<String, Object>();
        body.put("measuredAt", measuredAt);
        body.put("spo2", spo2);
        body.put("pulse", pulse);
        body.put("pi", pi);
        return body;
    }

    RestTestClient.ResponseSpec confirm(String session, Map<String, Object> body) {
        return http.post().uri("/api/readings")
                .cookie(SESSION_COOKIE, session)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange();
    }

    RestTestClient.ResponseSpec today(String session) {
        return http.get().uri("/api/readings")
                .cookie(SESSION_COOKIE, session)
                .exchange();
    }
}
