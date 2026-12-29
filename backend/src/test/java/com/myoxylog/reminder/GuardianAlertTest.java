package com.myoxylog.reminder;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import com.myoxylog.support.IntegrationTest;

/** 보호자 알림: the admin hears when an account they made has gone without readings. Synthetic data only. */
class GuardianAlertTest extends IntegrationTest {

    private static final String ADMIN_PHONE = "https://fcm.googleapis.com/fcm/send/synthetic-admin-phone";
    private static final String USERNAME = "synthetic-user";
    private static final String PASSWORD = "synthetic-password";
    private static final String KEY_65 = Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[65]);
    private static final String KEY_16 = Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[16]);

    @Autowired
    private GuardianAlerts alerts;

    private String admin;

    // DEFAULT_NOW is 2026-01-15T00:00Z = Thursday 2026-01-15 09:00 in Korea.

    @BeforeEach
    void anAccountWithAReadingOnThursday() {
        admin = loginAsAdmin();
        http.post().uri("/api/admin/accounts").cookie(SESSION_COOKIE, admin)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("username", USERNAME, "password", PASSWORD))
                .exchange().expectStatus().isCreated();
        addReading("2026-01-15T08:30:00+09:00");
        http.post().uri("/api/push-subscriptions").cookie(SESSION_COOKIE, admin)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("endpoint", ADMIN_PHONE, "keys", Map.of(
                        "p256dh", KEY_65, "auth", KEY_16)))
                .exchange().expectStatus().isNoContent();
    }

    @Test
    void itIsOffUntilTheAdminTurnsItOn() {
        http.get().uri("/api/admin/guardian-alert").cookie(SESSION_COOKIE, admin).exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.enabled").isEqualTo(false)
                .jsonPath("$.devices").isEqualTo(1);

        at("2026-01-17T12:00:00+09:00");
        alerts.sendDue();

        assertThat(push.sent()).isEmpty();
    }

    @Test
    void atNoonOnSaturdayTheAdminHearsThatNothingCameInSinceThursday() {
        turn(true);

        at("2026-01-17T11:50:00+09:00");
        alerts.sendDue();
        assertThat(push.sent()).isEmpty();

        at("2026-01-17T12:00:00+09:00");
        alerts.sendDue();
        at("2026-01-17T12:10:00+09:00");
        alerts.sendDue(); // the next run the same day does not repeat it

        assertThat(push.sent()).singleElement().satisfies(s -> {
            assertThat(s.endpoint()).isEqualTo(ADMIN_PHONE);
            assertThat(s.body()).isEqualTo("'synthetic-user' 계정에 어제부터 기록이 없어요. 마지막 기록은 1월 15일 (목)이에요.");
        });
    }

    @Test
    void aReadingYesterdayMeansNoAlert() {
        turn(true);
        at("2026-01-16T07:00:00+09:00");
        addReading("2026-01-16T07:00:00+09:00");

        at("2026-01-17T12:00:00+09:00");
        alerts.sendDue();

        assertThat(push.sent()).isEmpty();
    }

    @Test
    void whileNothingComesInItGoesOutAgainTheNextDayAndStopsOnceAReadingIsSaved() {
        turn(true);
        at("2026-01-17T12:00:00+09:00");
        alerts.sendDue();
        at("2026-01-18T12:00:00+09:00");
        alerts.sendDue();
        assertThat(push.sent()).hasSize(2);

        at("2026-01-18T18:00:00+09:00");
        addReading("2026-01-18T18:00:00+09:00");
        at("2026-01-19T12:00:00+09:00");
        alerts.sendDue();

        assertThat(push.sent()).hasSize(2);
    }

    @Test
    void turningItOffStopsIt() {
        turn(true);
        turn(false);

        at("2026-01-17T12:00:00+09:00");
        alerts.sendDue();

        assertThat(push.sent()).isEmpty();
    }

    @Test
    void anAccountWithNoReadingsYetIsLeftAlone() {
        http.post().uri("/api/admin/accounts").cookie(SESSION_COOKIE, admin)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("username", "synthetic-new", "password", PASSWORD))
                .exchange().expectStatus().isCreated();
        turn(true);

        at("2026-01-17T12:00:00+09:00");
        alerts.sendDue();

        assertThat(push.sent()).singleElement().satisfies(s -> assertThat(s.body()).contains(USERNAME));
    }

    @Test
    void aTestNotificationGoesToTheAdminsPhone() {
        http.post().uri("/api/admin/guardian-alert/test").cookie(SESSION_COOKIE, admin).exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.sent").isEqualTo(1);

        assertThat(push.sent()).singleElement().satisfies(s -> assertThat(s.body()).isEqualTo(GuardianAlerts.TEST_BODY));
    }

    @Test
    void onlyAnAdminCanUseIt() {
        String user = login(USERNAME, PASSWORD);

        http.get().uri("/api/admin/guardian-alert").cookie(SESSION_COOKIE, user).exchange()
                .expectStatus().isForbidden();
        http.put().uri("/api/admin/guardian-alert").cookie(SESSION_COOKIE, user)
                .contentType(MediaType.APPLICATION_JSON).body(Map.of("enabled", true))
                .exchange().expectStatus().isForbidden();
    }

    private void turn(boolean on) {
        http.put().uri("/api/admin/guardian-alert").cookie(SESSION_COOKIE, admin)
                .contentType(MediaType.APPLICATION_JSON).body(Map.of("enabled", on))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.enabled").isEqualTo(on);
    }

    private void addReading(String measuredAt) {
        String user = login(USERNAME, PASSWORD);
        http.post().uri("/api/readings").cookie(SESSION_COOKIE, user)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("measuredAt", measuredAt, "spo2", 95, "pulse", 72))
                .exchange().expectStatus().isCreated();
    }

    private void at(String koreanTime) {
        clock.setInstant(Instant.from(OffsetDateTime.parse(koreanTime)));
    }
}
