package com.myoxylog.summary;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;

import com.myoxylog.support.IntegrationTest;

/** 진료용 요약: counts, lowest, average and highest of the chosen days, and every reading. Synthetic data only. */
class VisitSummaryTest extends IntegrationTest {

    // DEFAULT_NOW is 2026-01-15T00:00Z = 2026-01-15 09:00 in Korea.

    private static final String USERNAME = "synthetic-user";
    private static final String PASSWORD = "synthetic-password";

    @Test
    void theSummaryHasEachDayAndTheWholePeriod() {
        String session = loginAsAdmin();
        save(session, "2026-01-14T08:00:00+09:00", 92, 90, "synthetic memo");
        save(session, "2026-01-14T20:00:00+09:00", 95, 81, null);
        save(session, "2026-01-15T07:00:00+09:00", 97, 70, null);
        save(session, "2026-01-01T07:00:00+09:00", 80, 120, null); // before the 14 days

        summary(session, "/api/summary?days=14")
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.username").isEqualTo(ADMIN_USERNAME)
                .jsonPath("$.from").isEqualTo("2026-01-02")
                .jsonPath("$.to").isEqualTo("2026-01-15")
                .jsonPath("$.daysWithReadings").isEqualTo(2)
                .jsonPath("$.overall.count").isEqualTo(3)
                .jsonPath("$.overall.spo2Minimum").isEqualTo(92)
                .jsonPath("$.overall.spo2Average").isEqualTo(94.7) // (92+95+97)/3
                .jsonPath("$.overall.spo2Maximum").isEqualTo(97)
                .jsonPath("$.overall.pulseMinimum").isEqualTo(70)
                .jsonPath("$.overall.pulseMaximum").isEqualTo(90)
                .jsonPath("$.days.length()").isEqualTo(14)
                .jsonPath("$.days[0].stats.count").isEqualTo(0)
                .jsonPath("$.days[0].stats.spo2Minimum").isEmpty()
                .jsonPath("$.days[12].date").isEqualTo("2026-01-14")
                .jsonPath("$.days[12].stats.count").isEqualTo(2)
                .jsonPath("$.days[12].stats.spo2Average").isEqualTo(93.5)
                .jsonPath("$.days[12].stats.pulseMaximum").isEqualTo(90)
                .jsonPath("$.readings.length()").isEqualTo(3)
                .jsonPath("$.readings[0].memo").isEqualTo("synthetic memo")
                .jsonPath("$.readings[2].spo2").isEqualTo(97);
    }

    @Test
    void aPeriodWithoutReadingsIsEmpty() {
        String session = loginAsAdmin();

        summary(session, "/api/summary?days=7")
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.overall.count").isEqualTo(0)
                .jsonPath("$.overall.spo2Average").isEmpty()
                .jsonPath("$.readings.length()").isEqualTo(0);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "93", "abc"})
    void onlyOneToNinetyTwoDays(String days) {
        summary(loginAsAdmin(), "/api/summary?days=" + days)
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.message").isEqualTo(VisitSummaryController.BAD_RANGE);
    }

    @Test
    void anAdminSeesTheSummaryOfAnAccountTheyMadeButNotOthers() {
        String admin = loginAsAdmin();
        long id = createAccount(admin, USERNAME);
        save(login(USERNAME, PASSWORD), "2026-01-15T07:00:00+09:00", 96, 75, null);

        summary(admin, "/api/admin/accounts/" + id + "/summary?days=14")
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.username").isEqualTo(USERNAME)
                .jsonPath("$.overall.count").isEqualTo(1);

        summary(admin, "/api/admin/accounts/999999/summary?days=14").expectStatus().isNotFound();
    }

    @Test
    void aUserCannotOpenTheAdminSummary() {
        String admin = loginAsAdmin();
        long id = createAccount(admin, USERNAME);

        summary(login(USERNAME, PASSWORD), "/api/admin/accounts/" + id + "/summary?days=14")
                .expectStatus().isForbidden();
    }

    private long createAccount(String admin, String username) {
        return http.post().uri("/api/admin/accounts").cookie(SESSION_COOKIE, admin)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("username", username, "password", PASSWORD))
                .exchange().expectStatus().isCreated()
                .returnResult(Map.class).getResponseBody().get("id") instanceof Number n ? n.longValue() : -1;
    }

    private org.springframework.test.web.servlet.client.RestTestClient.ResponseSpec summary(String session, String uri) {
        return http.get().uri(uri).cookie(SESSION_COOKIE, session).exchange();
    }

    private void save(String session, String measuredAt, int spo2, int pulse, String memo) {
        var body = new HashMap<String, Object>(Map.of("measuredAt", measuredAt, "spo2", spo2, "pulse", pulse));
        if (memo != null) body.put("memo", memo);
        http.post().uri("/api/readings").cookie(SESSION_COOKIE, session)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange().expectStatus().isCreated();
    }
}
