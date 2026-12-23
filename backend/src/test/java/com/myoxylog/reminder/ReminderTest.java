package com.myoxylog.reminder;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.interfaces.ECPublicKey;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

import com.myoxylog.support.IntegrationTest;

/** 기록 알림: times, turning them on for a phone, and when they go out. All data is synthetic. */
class ReminderTest extends IntegrationTest {

    private static final String ENDPOINT = "https://fcm.googleapis.com/fcm/send/synthetic-test-endpoint";

    @Autowired
    private Reminders reminders;

    @Test
    void timesAreSavedSortedWithoutDuplicatesAndComeWithTheServerKey() {
        String session = loginAsAdmin();

        put(session, Map.of("times", List.of("21:00", "09:00", "09:00"))).expectStatus().isOk();

        http.get().uri("/api/reminders").cookie(SESSION_COOKIE, session).exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.times.length()").isEqualTo(2)
                .jsonPath("$.times[0]").isEqualTo("09:00")
                .jsonPath("$.times[1]").isEqualTo("21:00")
                .jsonPath("$.publicKey").value(String.class,
                        k -> assertThat(Base64.getUrlDecoder().decode(k)).hasSize(65));
    }

    @Test
    void atMostSixTimesAndOnlyRealTimes() {
        String session = loginAsAdmin();

        put(session, Map.of("times", List.of("06:00", "08:00", "10:00", "12:00", "14:00", "16:00", "18:00")))
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.message").isEqualTo("알림은 하루 6번까지 정할 수 있어요.");
        put(session, Map.of("times", List.of("25:00"))).expectStatus().isBadRequest();
    }

    @Test
    void onlyARealPushServiceCanBeSubscribed() {
        String session = loginAsAdmin();

        subscribe(session, "http://fcm.googleapis.com/fcm/send/x").expectStatus().isBadRequest();
        subscribe(session, "https://example.com/push").expectStatus().isBadRequest();
        subscribe(session, "https://fcm.googleapis.com:8443/x").expectStatus().isBadRequest();
        subscribe(session, ENDPOINT).expectStatus().isNoContent();
    }

    // DEFAULT_NOW is 2026-01-15T00:00Z = 2026-01-15 09:00 in Korea.

    @Test
    void aReminderGoesOutOnceAtItsTime() {
        String session = loginAsAdmin();
        put(session, Map.of("times", List.of("09:00", "21:00"))).expectStatus().isOk();
        subscribe(session, ENDPOINT).expectStatus().isNoContent();

        reminders.sendDue();
        reminders.sendDue(); // the next minute's run does not send it again

        assertThat(push.sent()).singleElement().satisfies(s -> {
            assertThat(s.endpoint()).isEqualTo(ENDPOINT);
            assertThat(s.body()).isEqualTo(Reminders.BODY);
        });
    }

    @Test
    void aReminderLateByAFewMinutesStillGoesOutButNotLater() {
        String session = loginAsAdmin();
        put(session, Map.of("times", List.of("08:55", "08:40"))).expectStatus().isOk();
        subscribe(session, ENDPOINT).expectStatus().isNoContent();

        reminders.sendDue(); // 09:00: 08:55 is 5 minutes late, 08:40 is 20

        assertThat(push.sent()).hasSize(1);
    }

    @Test
    void noReminderWhenAReadingWasSavedWithinTheHour() {
        String session = loginAsAdmin();
        put(session, Map.of("times", List.of("09:00"))).expectStatus().isOk();
        subscribe(session, ENDPOINT).expectStatus().isNoContent();
        http.post().uri("/api/readings").cookie(SESSION_COOKIE, session)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("measuredAt", "2026-01-15T08:30:00+09:00", "spo2", 95, "pulse", 72))
                .exchange().expectStatus().isCreated();

        reminders.sendDue();

        assertThat(push.sent()).isEmpty();
    }

    @Test
    void theNextDayTheReminderGoesOutAgain() {
        String session = loginAsAdmin();
        put(session, Map.of("times", List.of("09:00"))).expectStatus().isOk();
        subscribe(session, ENDPOINT).expectStatus().isNoContent();

        reminders.sendDue();
        clock.setInstant(Instant.parse("2026-01-16T00:00:00Z"));
        reminders.sendDue();

        assertThat(push.sent()).hasSize(2);
    }

    @Test
    void aPhoneThatTurnedNotificationsOffIsForgotten() {
        String session = loginAsAdmin();
        subscribe(session, ENDPOINT).expectStatus().isNoContent();
        push.answer(PushGateway.Result.GONE);

        test(session).expectBody().jsonPath("$.sent").isEqualTo(0);
        push.answer(PushGateway.Result.SENT);

        test(session).expectBody().jsonPath("$.sent").isEqualTo(0);
        assertThat(push.sent()).isEmpty();
    }

    @Test
    void aTestNotificationGoesToThePhoneAndTurningOffStopsIt() {
        String session = loginAsAdmin();
        subscribe(session, ENDPOINT).expectStatus().isNoContent();

        test(session).expectStatus().isOk().expectBody().jsonPath("$.sent").isEqualTo(1);
        assertThat(push.sent()).singleElement().satisfies(s -> assertThat(s.body()).isEqualTo(Reminders.TEST_BODY));

        http.method(org.springframework.http.HttpMethod.DELETE).uri("/api/push-subscriptions")
                .cookie(SESSION_COOKIE, session).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("endpoint", ENDPOINT))
                .exchange().expectStatus().isNoContent();
        test(session).expectBody().jsonPath("$.sent").isEqualTo(0);
    }

    @Test
    void theDemoAccountCannotUseReminders() {
        var result = http.post().uri("/api/demo/login").exchange().expectStatus().isNoContent().returnResult();
        String session = sessionCookieFrom(result.getResponseHeaders());

        put(session, Map.of("times", List.of("09:00"))).expectStatus().isBadRequest()
                .expectBody().jsonPath("$.message").isEqualTo("체험 계정에서는 알림을 쓸 수 없어요.");
        subscribe(session, ENDPOINT).expectStatus().isBadRequest();
    }

    @Test
    void remindersNeedALogin() {
        http.get().uri("/api/reminders").exchange().expectStatus().isUnauthorized();
    }

    private RestTestClient.ResponseSpec put(String session, Object body) {
        return http.put().uri("/api/reminders").cookie(SESSION_COOKIE, session)
                .contentType(MediaType.APPLICATION_JSON).body(body).exchange();
    }

    private RestTestClient.ResponseSpec subscribe(String session, String endpoint) {
        var browserKey = WebPushCrypto.rawPublic((ECPublicKey) WebPushCrypto.newKeyPair().getPublic());
        var b64 = Base64.getUrlEncoder().withoutPadding();
        return http.post().uri("/api/push-subscriptions").cookie(SESSION_COOKIE, session)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("endpoint", endpoint,
                        "keys", Map.of("p256dh", b64.encodeToString(browserKey), "auth", b64.encodeToString(new byte[16]))))
                .exchange();
    }

    private RestTestClient.ResponseSpec test(String session) {
        return http.post().uri("/api/reminders/test").cookie(SESSION_COOKIE, session).exchange();
    }
}
