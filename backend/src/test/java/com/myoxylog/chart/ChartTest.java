package com.myoxylog.chart;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.client.RestTestClient;

import com.myoxylog.account.AccountRepository;
import com.myoxylog.account.Role;
import com.myoxylog.support.IntegrationTest;

/** Chart data: every reading as a point, plus each Korean day's average and minimum. All values are synthetic. */
class ChartTest extends IntegrationTest {

    // DEFAULT_NOW is 2026-01-15T00:00Z = 2026-01-15 09:00 in Korea.

    @Test
    void aReadingShowsAsAPointAndInItsDaysAverageAndMinimum() {
        String session = loginAsAdmin();
        save(session, "2026-01-15T08:30:00+09:00", 95, 72);

        chart(session, 7)
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.points.length()").isEqualTo(1)
                .jsonPath("$.points[0].measuredAt").isEqualTo("2026-01-14T23:30:00Z")
                .jsonPath("$.points[0].spo2").isEqualTo(95)
                .jsonPath("$.points[0].pulse").isEqualTo(72)
                .jsonPath("$.days[6].date").isEqualTo("2026-01-15")
                .jsonPath("$.days[6].spo2Average").isEqualTo(95.0)
                .jsonPath("$.days[6].spo2Minimum").isEqualTo(95)
                .jsonPath("$.days[6].pulseAverage").isEqualTo(72.0)
                .jsonPath("$.days[6].pulseMinimum").isEqualTo(72);
    }

    @Test
    void eachKoreanDayHasTheAverageAndMinimumOfItsReadings() {
        String session = loginAsAdmin();
        save(session, "2026-01-14T00:00:00+09:00", 92, 90); // 01-14, Korean midnight
        save(session, "2026-01-14T12:00:00+09:00", 95, 81);
        save(session, "2026-01-14T23:59:00+09:00", 96, 80); // still 01-14 in Korea (14:59Z)
        save(session, "2026-01-15T00:00:00+09:00", 97, 70); // 01-15

        chart(session, 7)
                .expectBody()
                .jsonPath("$.points.length()").isEqualTo(4)
                .jsonPath("$.days[5].date").isEqualTo("2026-01-14")
                .jsonPath("$.days[5].spo2Average").isEqualTo(94.3)  // (92+95+96)/3 = 94.33
                .jsonPath("$.days[5].spo2Minimum").isEqualTo(92)
                .jsonPath("$.days[5].pulseAverage").isEqualTo(83.7) // (90+81+80)/3 = 83.67
                .jsonPath("$.days[5].pulseMinimum").isEqualTo(80)
                .jsonPath("$.days[6].date").isEqualTo("2026-01-15")
                .jsonPath("$.days[6].spo2Average").isEqualTo(97.0)
                .jsonPath("$.days[6].pulseMinimum").isEqualTo(70);
    }

    @Test
    void daysWithoutReadingsArePresentButEmpty() {
        String session = loginAsAdmin();
        save(session, "2026-01-10T10:00:00+09:00", 94, 75);
        save(session, "2026-01-15T08:00:00+09:00", 95, 72);

        chart(session, 7)
                .expectBody()
                .jsonPath("$.from").isEqualTo("2026-01-09")
                .jsonPath("$.to").isEqualTo("2026-01-15")
                .jsonPath("$.days.length()").isEqualTo(7)
                .jsonPath("$.days[0].date").isEqualTo("2026-01-09")
                .jsonPath("$.days[0].spo2Average").isEmpty()
                .jsonPath("$.days[0].spo2Minimum").isEmpty()
                .jsonPath("$.days[0].pulseAverage").isEmpty()
                .jsonPath("$.days[0].pulseMinimum").isEmpty()
                .jsonPath("$.days[1].spo2Minimum").isEqualTo(94)
                .jsonPath("$.days[3].date").isEqualTo("2026-01-12")
                .jsonPath("$.days[3].spo2Average").isEmpty();
    }

    @Test
    void theRangeDecidesWhichDaysAreShown() {
        String session = loginAsAdmin();
        save(session, "2025-12-17T10:00:00+09:00", 91, 88); // 30th day back, counting today
        save(session, "2025-12-16T23:59:00+09:00", 90, 89); // 31st day back
        save(session, "2026-01-08T23:59:00+09:00", 93, 77); // 8th day back
        save(session, "2026-01-09T00:00:00+09:00", 94, 76); // 7th day back

        chart(session, 7)
                .expectBody()
                .jsonPath("$.days.length()").isEqualTo(7)
                .jsonPath("$.points.length()").isEqualTo(1)
                .jsonPath("$.points[0].pulse").isEqualTo(76);
        chart(session, 30)
                .expectBody()
                .jsonPath("$.from").isEqualTo("2025-12-17")
                .jsonPath("$.days.length()").isEqualTo(30)
                .jsonPath("$.points.length()").isEqualTo(3)
                .jsonPath("$.points[0].pulse").isEqualTo(88);
    }

    @Test
    void todayFollowsTheKoreanClock() {
        String session = loginAsAdmin();
        clock.setInstant(Instant.parse("2026-01-15T15:00:00Z")); // 2026-01-16 00:00 in Korea

        chart(session, 7)
                .expectBody()
                .jsonPath("$.to").isEqualTo("2026-01-16")
                .jsonPath("$.days[6].date").isEqualTo("2026-01-16");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "367", "abc", ""})
    void anImpossibleRangeIsRefusedPlainly(String days) {
        String session = loginAsAdmin();

        http.get().uri("/api/chart?days=" + days)
                .cookie(SESSION_COOKIE, session)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.message").isEqualTo("기간을 다시 골라 주세요.");
    }

    @Test
    void onlyYourOwnReadingsAreShown() {
        String admin = loginAsAdmin();
        String user = createUserAndLogIn("synthetic-user");
        save(admin, "2026-01-15T08:00:00+09:00", 95, 80);
        save(user, "2026-01-15T08:10:00+09:00", 91, 99);

        chart(user, 7)
                .expectBody()
                .jsonPath("$.points.length()").isEqualTo(1)
                .jsonPath("$.points[0].pulse").isEqualTo(99)
                .jsonPath("$.days[6].pulseMinimum").isEqualTo(99);
        chart(admin, 7)
                .expectBody()
                .jsonPath("$.points.length()").isEqualTo(1)
                .jsonPath("$.points[0].pulse").isEqualTo(80);
    }

    @Test
    void chartNeedsLogin() {
        http.get().uri("/api/chart?days=7").exchange().expectStatus().isUnauthorized();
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

    void save(String session, String measuredAt, int spo2, int pulse) {
        var body = new LinkedHashMap<String, Object>();
        body.put("measuredAt", measuredAt);
        body.put("spo2", spo2);
        body.put("pulse", pulse);
        http.post().uri("/api/readings")
                .cookie(SESSION_COOKIE, session)
                .contentType(MediaType.APPLICATION_JSON)
                .body((Map<String, Object>) body)
                .exchange()
                .expectStatus().isCreated();
    }

    RestTestClient.ResponseSpec chart(String session, int days) {
        return http.get().uri("/api/chart?days=" + days)
                .cookie(SESSION_COOKIE, session)
                .exchange();
    }
}
