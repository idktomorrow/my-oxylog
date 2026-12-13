package com.myoxylog.quota;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.util.LinkedMultiValueMap;

import com.myoxylog.account.AccountRepository;
import com.myoxylog.account.Role;
import com.myoxylog.recognition.RecognitionUsage;
import com.myoxylog.recognition.Recognitions;
import com.myoxylog.support.FakeRecognizer;
import com.myoxylog.support.IntegrationTest;
import com.myoxylog.support.SyntheticPhotos;

/**
 * Recognition limits (인식 한도): a daily count per account and a monthly cost cap for everyone.
 * Over a limit the AI is not asked, and the user types the numbers in with the photo attached.
 * The AI is a fake with a synthetic price (see IntegrationTest); photos are generated.
 */
class RecognitionQuotaTest extends IntegrationTest {

    // DEFAULT_NOW is 2026-01-15T00:00Z = 2026-01-15 09:00 in Korea.

    static final String DAILY_LIMIT_MESSAGE = "오늘은 사진으로 읽을 수 있는 횟수를 다 썼어요. 오늘은 숫자를 직접 넣어 주세요.";

    @Test
    void afterThirtyRecognitionsInADayTheAiIsNotAskedAndTheUserEntersTheNumbersWithThePhoto() {
        String session = loginAsAdmin();
        for (int i = 0; i < 30; i++) {
            assertThat(uploadOk(session).status()).isEqualTo("RECOGNIZED");
        }

        var over = uploadOk(session);

        assertThat(over.status()).isEqualTo("LIMIT_REACHED");
        assertThat(over.message()).isEqualTo(DAILY_LIMIT_MESSAGE);
        assertThat(over.spo2()).isNull();
        assertThat(recognizer.calls()).isEqualTo(30);

        var body = reading("2026-01-15T08:55:00+09:00", 96, 72);
        body.put("photoId", over.photoId());
        confirm(session, body).expectStatus().isCreated();
        http.get().uri("/api/readings").cookie(SESSION_COOKIE, session).exchange()
                .expectBody()
                .jsonPath("$[0].photoId").isEqualTo((int) over.photoId())
                .jsonPath("$[0].recognizedSpo2").isEmpty();
    }

    @Test
    void anAccountCanHaveItsOwnDailyLimitAndOtherAccountsKeepTheirs() {
        String limited = createUserAndLogIn("synthetic-limited");
        dailyLimits.set(accountId("synthetic-limited"), 2);
        String admin = loginAsAdmin();

        uploadOk(limited);
        uploadOk(limited);
        assertThat(uploadOk(limited).status()).isEqualTo("LIMIT_REACHED");

        assertThat(uploadOk(admin).status()).isEqualTo("RECOGNIZED");
        assertThat(recognizer.calls()).isEqualTo(3);
    }

    @Test
    void theDailyCountStartsAgainAtMidnightKoreanTime() {
        String session = createUserAndLogIn("synthetic-limited");
        dailyLimits.set(accountId("synthetic-limited"), 1);
        clock.setInstant(Instant.parse("2026-01-15T14:00:00Z")); // 23:00 in Korea
        uploadOk(session);

        clock.setInstant(Instant.parse("2026-01-15T14:59:59Z")); // 23:59:59 in Korea
        var stillToday = uploadOk(session);
        assertThat(stillToday.status()).isEqualTo("LIMIT_REACHED");
        assertThat(stillToday.message()).isEqualTo(DAILY_LIMIT_MESSAGE);

        clock.setInstant(Instant.parse("2026-01-15T15:00:00Z")); // next day 00:00 in Korea
        assertThat(uploadOk(session).status()).isEqualTo("RECOGNIZED");
    }

    @Test
    void whenThisMonthsCostReachesFiveDollarsNoAccountGetsRecognitions() {
        String first = createUserAndLogIn("synthetic-first");
        String second = createUserAndLogIn("synthetic-second");
        // Fake price: $1 per million input tokens, $5 per million output tokens → $2.50 per call.
        recognizer.usesTokens(2_000_000, 100_000);

        assertThat(uploadOk(first).status()).isEqualTo("RECOGNIZED");
        assertThat(uploadOk(second).status()).isEqualTo("RECOGNIZED"); // $5.00 reached

        var over = uploadOk(first);
        assertThat(over.status()).isEqualTo("LIMIT_REACHED");
        assertThat(over.message()).isEqualTo(MONTHLY_LIMIT_MESSAGE);
        assertThat(uploadOk(second).status()).isEqualTo("LIMIT_REACHED");
        assertThat(uploadOk(loginAsAdmin()).status()).isEqualTo("LIMIT_REACHED");
        assertThat(recognizer.calls()).isEqualTo(2);
    }

    @Test
    void justUnderTheMonthlyCapRecognitionsGoOn() {
        String session = loginAsAdmin();
        recognizer.usesTokens(2_000_000, 99_999); // just under $2.50 per call

        uploadOk(session);
        uploadOk(session);

        assertThat(uploadOk(session).status()).isEqualTo("RECOGNIZED");
    }

    @Test
    void theMonthlyCostStartsAgainOnTheFirstDayOfTheMonthKoreanTime() {
        String session = loginAsAdmin();
        recognizer.usesTokens(5_000_000, 0); // $5.00 in one call
        clock.setInstant(Instant.parse("2026-01-31T14:00:00Z")); // Jan 31 23:00 in Korea
        uploadOk(session);

        clock.setInstant(Instant.parse("2026-01-31T14:59:59Z")); // Jan 31 23:59:59 in Korea
        assertThat(uploadOk(session).message()).isEqualTo(MONTHLY_LIMIT_MESSAGE);

        clock.setInstant(Instant.parse("2026-01-31T15:00:00Z")); // Feb 1 00:00 in Korea
        assertThat(uploadOk(session).status()).isEqualTo("RECOGNIZED");
    }

    @Test
    void recognitionsStoppedByALimitAreNotCountedAsUsage() {
        String session = loginAsAdmin();
        recognizer.usesTokens(5_000_000, 0);
        uploadOk(session);
        uploadOk(session);
        uploadOk(session);

        assertThat(recognitions.usageSince(Instant.parse("2026-01-01T00:00:00Z")))
                .containsExactly(new RecognitionUsage(FakeRecognizer.MODEL, 1, 5_000_000, 0));
    }

    @Test
    void aDatedModelNameInTheProvidersAnswerDoesNotStopRecognitions() {
        // The provider may answer with a dated id (e.g. "...-20260101") instead of the configured
        // name the prices are set for; cost must still be counted under the configured name.
        String session = loginAsAdmin();
        recognizer.reportsModel(FakeRecognizer.MODEL + "-20260101");

        assertThat(uploadOk(session).status()).isEqualTo("RECOGNIZED");
        assertThat(uploadOk(session).status()).isEqualTo("RECOGNIZED");
        assertThat(recognitions.usageSince(Instant.parse("2026-01-01T00:00:00Z")))
                .containsExactly(new RecognitionUsage(FakeRecognizer.MODEL, 2, 3000, 80));
    }

    // ---- helpers ----

    static final String MONTHLY_LIMIT_MESSAGE = "이번 달은 사진으로 더 읽을 수 없어요. 숫자를 직접 넣어 주세요.";

    @Autowired
    Recognitions recognitions;

    @Autowired
    AccountDailyLimits dailyLimits;

    @Autowired
    AccountRepository accounts;

    @Autowired
    PasswordEncoder passwordEncoder;

    /** Test setup only: seed a plain synthetic user directly. */
    String createUserAndLogIn(String username) {
        String password = username + "-password";
        accounts.insert(username, passwordEncoder.encode(password), Role.USER, clock.instant());
        return login(username, password);
    }

    long accountId(String username) {
        return accounts.findByUsername(username).orElseThrow().id();
    }

    record Uploaded(long photoId, String status, Integer spo2, Integer pulse, BigDecimal pi, String message) {}

    Uploaded uploadOk(String session) {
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
                .expectBody(Uploaded.class)
                .returnResult().getResponseBody();
    }

    static Map<String, Object> reading(String measuredAt, int spo2, int pulse) {
        var body = new LinkedHashMap<String, Object>();
        body.put("measuredAt", measuredAt);
        body.put("spo2", spo2);
        body.put("pulse", pulse);
        return body;
    }

    RestTestClient.ResponseSpec confirm(String session, Map<String, Object> body) {
        return http.post().uri("/api/readings")
                .cookie(SESSION_COOKIE, session)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange();
    }
}
