package com.myoxylog.demo;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.util.LinkedMultiValueMap;

import com.myoxylog.support.IntegrationTest;
import com.myoxylog.support.SyntheticPhotos;

/**
 * The demo account is open to anyone on the internet, so it must not become a free photo store or
 * a way to fill the database. Real accounts are not affected by any of this.
 */
class DemoAbuseTest extends IntegrationTest {

    static final String DEMO_UPLOADS_USED = "체험 계정은 오늘 사진을 더 올릴 수 없어요. 숫자를 직접 넣어 볼 수 있어요.";

    @Test
    void oneComputerCanPressTheDemoButtonOnlySoOftenPerHour() {
        for (int i = 0; i < 10; i++) {
            demoLoginRequest().expectStatus().isNoContent();
        }

        demoLoginRequest()
                .expectStatus().isEqualTo(429)
                .expectHeader().doesNotExist("Set-Cookie")
                .expectBody().jsonPath("$.message").isEqualTo("체험하기를 너무 여러 번 눌렀어요. 잠시 뒤 다시 해 주세요.");

        clock.advance(Duration.ofHours(1));
        demoLoginRequest().expectStatus().isNoContent();
    }

    @Test
    void theDemoAccountCannotUploadMoreThanItsDailyLimit() {
        String session = demoLogin();
        for (int i = 0; i < 10; i++) {
            upload(session).expectStatus().isCreated();
        }

        upload(session)
                .expectStatus().isEqualTo(429)
                .expectBody().jsonPath("$.message").isEqualTo(DEMO_UPLOADS_USED);

        clock.advance(Duration.ofDays(1));
        upload(session).expectStatus().isCreated();
    }

    @Test
    void uploadsStopEvenWhenTheAiIsDownAndNothingIsCounted() {
        recognizer.isDown();
        String session = demoLogin();
        for (int i = 0; i < 10; i++) {
            upload(session).expectStatus().isCreated();
        }

        upload(session).expectStatus().isEqualTo(429);
    }

    @Test
    void theDemoAccountKeepsAtMostSixtyPhotos() {
        String session = demoLogin();
        int stored = 0;
        for (int day = 0; day < 10; day++) {
            for (int i = 0; i < 10; i++) {
                var status = upload(session).expectBody().returnResult().getStatus().value();
                if (status == 201) {
                    stored++;
                }
            }
            clock.advance(Duration.ofDays(1));
        }

        assertThat(stored).isLessThan(60).isGreaterThan(30); // the synthetic photos count too
        upload(session)
                .expectStatus().isEqualTo(429);
    }

    @Test
    void realAccountsAreNotLimitedByTheDemoRules() {
        String admin = loginAsAdmin();
        for (int i = 0; i < 31; i++) {
            upload(admin).expectStatus().isCreated();
        }
    }

    // ---- helpers ----

    private RestTestClient.ResponseSpec demoLoginRequest() {
        return http.post().uri("/api/demo/login").exchange();
    }

    private String demoLogin() {
        return sessionCookieFrom(demoLoginRequest().expectStatus().isNoContent().returnResult().getResponseHeaders());
    }

    private RestTestClient.ResponseSpec upload(String session) {
        var parts = new LinkedMultiValueMap<String, Object>();
        parts.add("photo", new ByteArrayResource(SyntheticPhotos.jpeg(300, 200)) {
            @Override
            public String getFilename() {
                return "synthetic.jpg";
            }
        });
        return http.post().uri("/api/photos").cookie(SESSION_COOKIE, session)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(parts)
                .exchange();
    }
}
