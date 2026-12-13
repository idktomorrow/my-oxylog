package com.myoxylog.quota;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.util.LinkedMultiValueMap;

import com.myoxylog.support.IntegrationTest;
import com.myoxylog.support.SyntheticPhotos;

/** The limits come from configuration (here: 2 a day, $1 a month instead of 30 and $5). */
@TestPropertySource(properties = {"app.quota.daily-limit=2", "app.quota.monthly-budget-usd=1.00"})
class ConfiguredQuotaTest extends IntegrationTest {

    @Test
    void theDailyLimitComesFromConfiguration() {
        String session = loginAsAdmin();
        upload(session);
        upload(session);

        assertThat(upload(session).status()).isEqualTo("LIMIT_REACHED");
    }

    @Test
    void theMonthlyCapComesFromConfiguration() {
        String session = loginAsAdmin();
        recognizer.usesTokens(1_000_000, 0); // $1.00 at the fake price

        upload(session);

        var over = upload(session);
        assertThat(over.status()).isEqualTo("LIMIT_REACHED");
        assertThat(over.message()).isEqualTo(RecognitionQuotaTest.MONTHLY_LIMIT_MESSAGE);
    }

    RecognitionQuotaTest.Uploaded upload(String session) {
        var parts = new LinkedMultiValueMap<String, Object>();
        parts.add("photo", new ByteArrayResource(SyntheticPhotos.jpeg(200, 150)) {
            @Override
            public String getFilename() {
                return "synthetic.jpg";
            }
        });
        return http.post().uri("/api/photos")
                .cookie(SESSION_COOKIE, session)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(parts)
                .exchange()
                .expectStatus().isCreated()
                .expectBody(RecognitionQuotaTest.Uploaded.class)
                .returnResult().getResponseBody();
    }
}
