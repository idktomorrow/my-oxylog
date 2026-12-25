package com.myoxylog.reading;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.client.RestTestClient;

import com.myoxylog.account.AccountRepository;
import com.myoxylog.account.Role;
import com.myoxylog.support.IntegrationTest;

/** Manual entry of a reading (no photo) and today's list. All values are synthetic. */
class ManualReadingTest extends IntegrationTest {

    // DEFAULT_NOW is 2026-01-15T00:00Z = 2026-01-15 09:00 in Korea.

    @Test
    void savedReadingShowsUpInTodaysList() {
        String session = loginAsAdmin();

        create(session, reading("2026-01-15T08:30:00+09:00", 95, 72, 3.4))
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.id").isNotEmpty()
                .jsonPath("$.spo2").isEqualTo(95);

        today(session)
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.length()").isEqualTo(1)
                .jsonPath("$[0].measuredAt").isEqualTo("2026-01-14T23:30:00Z")
                .jsonPath("$[0].spo2").isEqualTo(95)
                .jsonPath("$[0].pulse").isEqualTo(72)
                .jsonPath("$[0].pi").isEqualTo(3.4);
    }

    @Test
    void activityBreathlessnessAndOxygenAreSavedWithTheReading() {
        String session = loginAsAdmin();
        var body = reading("2026-01-15T08:30:00+09:00", 93, 88, 1.2);
        body.put("activity", "AFTER_EXERCISE");
        body.put("breathlessness", "SLIGHT");
        body.put("oxygenInUse", true);

        create(session, body).expectStatus().isCreated();

        today(session)
                .expectBody()
                .jsonPath("$[0].activity").isEqualTo("AFTER_EXERCISE")
                .jsonPath("$[0].breathlessness").isEqualTo("SLIGHT")
                .jsonPath("$[0].oxygenInUse").isEqualTo(true);
    }

    @Test
    void aMemoIsSavedWithoutSurroundingSpaces() {
        String session = loginAsAdmin();
        var body = reading("2026-01-15T08:30:00+09:00", 94, 90, null);
        body.put("memo", "  계단 올라온 직후 ");

        create(session, body).expectStatus().isCreated();

        today(session).expectBody().jsonPath("$[0].memo").isEqualTo("계단 올라온 직후");
    }

    @Test
    void aBlankMemoIsKeptAsNoMemo() {
        String session = loginAsAdmin();
        var body = reading("2026-01-15T08:30:00+09:00", 94, 90, null);
        body.put("memo", "   ");

        create(session, body).expectStatus().isCreated();

        today(session).expectBody().jsonPath("$[0].memo").isEmpty();
    }

    @Test
    void aMemoLongerThan200CharactersIsRefusedPlainly() {
        String session = loginAsAdmin();
        var ok = reading("2026-01-15T08:30:00+09:00", 94, 90, null);
        ok.put("memo", "가".repeat(200));
        var tooLong = reading("2026-01-15T08:31:00+09:00", 94, 90, null);
        tooLong.put("memo", "가".repeat(201));

        create(session, ok).expectStatus().isCreated();
        create(session, tooLong)
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.message").isEqualTo("메모는 200자까지 적을 수 있어요.");
    }

    @Test
    void piAndAllOptionalItemsCanBeLeftEmpty() {
        String session = loginAsAdmin();

        create(session, reading("2026-01-15T08:30:00+09:00", 96, 70, null)).expectStatus().isCreated();

        today(session)
                .expectBody()
                .jsonPath("$.length()").isEqualTo(1)
                .jsonPath("$[0].pi").isEmpty()
                .jsonPath("$[0].activity").isEmpty()
                .jsonPath("$[0].breathlessness").isEmpty()
                .jsonPath("$[0].oxygenInUse").isEmpty()
                .jsonPath("$[0].memo").isEmpty();
    }

    @Test
    void spo2Outside0To100IsNotSavedAndExplainedPlainly() {
        String session = loginAsAdmin();

        create(session, reading("2026-01-15T08:30:00+09:00", 101, 72, null))
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.message").isEqualTo("산소포화도는 0에서 100 사이 숫자로 넣어 주세요.");

        today(session).expectBody().jsonPath("$.length()").isEqualTo(0);
    }

    static Stream<Arguments> nonsensicalReadings() {
        return Stream.of(
                Arguments.of("no SpO2", reading("2026-01-15T08:30:00+09:00", null, 72, null),
                        "산소포화도는 0에서 100 사이 숫자로 넣어 주세요."),
                Arguments.of("negative SpO2", reading("2026-01-15T08:30:00+09:00", -1, 72, null),
                        "산소포화도는 0에서 100 사이 숫자로 넣어 주세요."),
                Arguments.of("no pulse", reading("2026-01-15T08:30:00+09:00", 95, null, null),
                        "맥박은 1에서 300 사이 숫자로 넣어 주세요."),
                Arguments.of("pulse 0", reading("2026-01-15T08:30:00+09:00", 95, 0, null),
                        "맥박은 1에서 300 사이 숫자로 넣어 주세요."),
                Arguments.of("pulse 301", reading("2026-01-15T08:30:00+09:00", 95, 301, null),
                        "맥박은 1에서 300 사이 숫자로 넣어 주세요."),
                Arguments.of("negative PI", reading("2026-01-15T08:30:00+09:00", 95, 72, -0.1),
                        "PI는 0에서 30 사이 숫자로 넣어 주세요. 모르면 비워 두세요."),
                Arguments.of("PI 30.1", reading("2026-01-15T08:30:00+09:00", 95, 72, 30.1),
                        "PI는 0에서 30 사이 숫자로 넣어 주세요. 모르면 비워 두세요."),
                Arguments.of("no time", reading(null, 95, 72, null),
                        "측정 시각을 넣어 주세요."),
                Arguments.of("time in the future", reading("2026-01-15T09:10:00+09:00", 95, 72, null),
                        "측정 시각이 지금보다 뒤예요. 시각을 다시 확인해 주세요."));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("nonsensicalReadings")
    void nonsensicalValuesAreNotSavedAndExplainedPlainly(String name, Map<String, Object> body, String message) {
        String session = loginAsAdmin();

        create(session, body)
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.message").isEqualTo(message);

        today(session).expectBody().jsonPath("$.length()").isEqualTo(0);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("decimalVitals")
    void aDecimalSpo2OrPulseIsRefusedRatherThanCutOff(String name, Map<String, Object> body) {
        String session = loginAsAdmin();

        create(session, body)
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.message").isEqualTo("입력한 내용을 다시 확인해 주세요.");

        today(session).expectBody().jsonPath("$.length()").isEqualTo(0);
    }

    static Stream<Arguments> decimalVitals() {
        return Stream.of(
                Arguments.of("SpO2 95.7", Map.of("measuredAt", "2026-01-15T08:30:00+09:00", "spo2", 95.7, "pulse", 72)),
                Arguments.of("pulse 72.5", Map.of("measuredAt", "2026-01-15T08:30:00+09:00", "spo2", 95, "pulse", 72.5)));
    }

    @Test
    void garbledInputIsNotSavedAndExplainedPlainly() {
        String session = loginAsAdmin();
        var body = reading("2026-01-15T08:30:00+09:00", 95, 72, null);
        body.put("activity", "DANCING");

        create(session, body)
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.message").isEqualTo("입력한 내용을 다시 확인해 주세요.");

        today(session).expectBody().jsonPath("$.length()").isEqualTo(0);
    }

    @Test
    void todaysListIsInTimeOrderAndSplitAtKoreanMidnight() {
        String session = loginAsAdmin();
        create(session, reading("2026-01-15T08:00:00+09:00", 95, 80, null)).expectStatus().isCreated();
        create(session, reading("2026-01-14T23:59:00+09:00", 94, 81, null)).expectStatus().isCreated(); // yesterday
        create(session, reading("2026-01-15T00:00:00+09:00", 96, 82, null)).expectStatus().isCreated();
        create(session, reading("2026-01-15T07:00:00+09:00", 97, 83, null)).expectStatus().isCreated();

        today(session)
                .expectBody()
                .jsonPath("$.length()").isEqualTo(3)
                .jsonPath("$[0].pulse").isEqualTo(82)
                .jsonPath("$[1].pulse").isEqualTo(83)
                .jsonPath("$[2].pulse").isEqualTo(80);
    }

    @Test
    void anotherDaysListCanBeAskedForByKoreanDate() {
        String session = loginAsAdmin();
        create(session, reading("2026-01-14T23:59:00+09:00", 94, 81, null)).expectStatus().isCreated();
        create(session, reading("2026-01-15T00:00:00+09:00", 96, 82, null)).expectStatus().isCreated();

        http.get().uri("/api/readings?date=2026-01-14")
                .cookie(SESSION_COOKIE, session)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.length()").isEqualTo(1)
                .jsonPath("$[0].pulse").isEqualTo(81);
    }

    @Test
    void otherPeoplesReadingsAreNotShown() {
        String admin = loginAsAdmin();
        String user = createUserAndLogIn("synthetic-user");
        create(admin, reading("2026-01-15T08:00:00+09:00", 95, 80, null)).expectStatus().isCreated();
        create(user, reading("2026-01-15T08:10:00+09:00", 91, 99, null)).expectStatus().isCreated();

        today(user)
                .expectBody()
                .jsonPath("$.length()").isEqualTo(1)
                .jsonPath("$[0].pulse").isEqualTo(99);
        today(admin)
                .expectBody()
                .jsonPath("$.length()").isEqualTo(1)
                .jsonPath("$[0].pulse").isEqualTo(80);
    }

    @Test
    void readingsNeedLogin() {
        http.get().uri("/api/readings").exchange().expectStatus().isUnauthorized();
        http.post().uri("/api/readings")
                .contentType(MediaType.APPLICATION_JSON)
                .body(reading("2026-01-15T08:00:00+09:00", 95, 80, null))
                .exchange()
                .expectStatus().isUnauthorized();
    }

    // ---- helpers ----

    @Autowired
    AccountRepository accounts;

    @Autowired
    PasswordEncoder passwordEncoder;

    /** Test setup only: there is no account-creation API yet, so seed a plain user directly. */
    String createUserAndLogIn(String username) {
        String password = username + "-password";
        accounts.insert(username, passwordEncoder.encode(password), Role.USER, clock.instant());
        return login(username, password);
    }

    static Map<String, Object> reading(String measuredAt, Integer spo2, Integer pulse, Double pi) {
        var body = new LinkedHashMap<String, Object>();
        body.put("measuredAt", measuredAt);
        body.put("spo2", spo2);
        body.put("pulse", pulse);
        body.put("pi", pi);
        return body;
    }

    RestTestClient.ResponseSpec create(String session, Map<String, Object> body) {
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
