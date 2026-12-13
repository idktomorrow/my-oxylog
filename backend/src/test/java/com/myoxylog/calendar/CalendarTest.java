package com.myoxylog.calendar;

import java.time.Duration;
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
import com.myoxylog.support.IntegrationTest;
import com.myoxylog.support.SyntheticPhotos;

/** Monthly calendar (달력): which Korean days have readings, and a thumbnail per day. All synthetic. */
class CalendarTest extends IntegrationTest {

    // DEFAULT_NOW is 2026-01-15T00:00Z = 2026-01-15 09:00 in Korea.

    @Test
    void eachDayWithReadingsShowsItsCountAndTheLatestPhotoOfThatDay() {
        String mom = createUserAndLogIn("synthetic-mom");
        long morningPhoto = uploadPhoto(mom);
        save(mom, reading("2026-01-15T06:00:00+09:00", 95, 72, morningPhoto));
        long laterPhoto = uploadPhoto(mom);
        save(mom, reading("2026-01-15T07:00:00+09:00", 94, 75, laterPhoto));
        save(mom, reading("2026-01-15T08:00:00+09:00", 96, 70, null)); // latest, but no photo
        save(mom, reading("2026-01-03T10:00:00+09:00", 97, 68, null));  // a day without photos

        calendar(mom, "2026-01")
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.month").isEqualTo("2026-01")
                .jsonPath("$.days.length()").isEqualTo(2)
                .jsonPath("$.days[0].date").isEqualTo("2026-01-03")
                .jsonPath("$.days[0].readingCount").isEqualTo(1)
                .jsonPath("$.days[0].thumbnailPhotoId").isEmpty()
                .jsonPath("$.days[1].date").isEqualTo("2026-01-15")
                .jsonPath("$.days[1].readingCount").isEqualTo(3)
                .jsonPath("$.days[1].thumbnailPhotoId").isEqualTo((int) laterPhoto);
    }

    @Test
    void daysAndMonthsFollowKoreanTime() {
        String mom = createUserAndLogIn("synthetic-mom");
        clock.advance(Duration.ofDays(30)); // so February readings are not in the future
        save(mom, reading("2026-02-01T00:30:00+09:00", 95, 72, null)); // still 2026-01-31 in UTC
        save(mom, reading("2026-01-31T23:30:00+09:00", 94, 72, null));

        calendar(mom, "2026-01")
                .expectBody()
                .jsonPath("$.days.length()").isEqualTo(1)
                .jsonPath("$.days[0].date").isEqualTo("2026-01-31");
        calendar(mom, "2026-02")
                .expectBody()
                .jsonPath("$.days.length()").isEqualTo(1)
                .jsonPath("$.days[0].date").isEqualTo("2026-02-01");
    }

    @Test
    void theCalendarShowsOnlyTheUsersOwnReadings() {
        String mom = createUserAndLogIn("synthetic-mom");
        String other = createUserAndLogIn("synthetic-other");
        save(other, reading("2026-01-10T10:00:00+09:00", 95, 72, uploadPhoto(other)));

        calendar(mom, "2026-01").expectBody().jsonPath("$.days.length()").isEqualTo(0);
    }

    @Test
    void withoutAMonthItShowsThisMonthInKoreanTime() {
        String mom = createUserAndLogIn("synthetic-mom");
        save(mom, reading("2026-01-15T08:00:00+09:00", 95, 72, null));

        http.get().uri("/api/calendar").cookie(SESSION_COOKIE, mom).exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.month").isEqualTo("2026-01")
                .jsonPath("$.days.length()").isEqualTo(1);
    }

    @Test
    void aMonthThatIsNotAMonthIsRefusedPlainly() {
        String mom = createUserAndLogIn("synthetic-mom");

        calendar(mom, "2026-13")
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.message").isEqualTo("달을 잘못 골랐어요. 다시 골라 주세요.");
    }

    @Test
    void theCalendarNeedsLogin() {
        http.get().uri("/api/calendar?month=2026-01").exchange().expectStatus().isUnauthorized();
    }

    // ---- helpers ----

    @Autowired
    AccountRepository accounts;

    @Autowired
    PasswordEncoder passwordEncoder;

    String createUserAndLogIn(String username) {
        String password = username + "-password";
        accounts.insert(username, passwordEncoder.encode(password), Role.USER, clock.instant());
        return login(username, password);
    }

    RestTestClient.ResponseSpec calendar(String session, String month) {
        return http.get().uri("/api/calendar?month={month}", month).cookie(SESSION_COOKIE, session).exchange();
    }

    record Uploaded(long photoId) {}

    long uploadPhoto(String session) {
        var parts = new LinkedMultiValueMap<String, Object>();
        parts.add("photo", new ByteArrayResource(SyntheticPhotos.jpeg(600, 400)) {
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
                .expectBody(Uploaded.class).returnResult().getResponseBody().photoId();
    }

    static Map<String, Object> reading(String measuredAt, int spo2, int pulse, Long photoId) {
        var body = new LinkedHashMap<String, Object>();
        body.put("measuredAt", measuredAt);
        body.put("spo2", spo2);
        body.put("pulse", pulse);
        body.put("photoId", photoId);
        return body;
    }

    void save(String session, Map<String, Object> body) {
        http.post().uri("/api/readings")
                .cookie(SESSION_COOKIE, session)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange()
                .expectStatus().isCreated();
    }
}
