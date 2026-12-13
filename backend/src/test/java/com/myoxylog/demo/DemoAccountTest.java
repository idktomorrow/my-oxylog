package com.myoxylog.demo;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;

import com.myoxylog.support.IntegrationTest;
import com.myoxylog.support.SyntheticPhotos;

/**
 * 체험 계정 (demo account): portfolio visitors get in with one button and see synthetic data only.
 */
class DemoAccountTest extends IntegrationTest {

    @Test
    void theLoginScreenCanAskWhetherTheDemoIsOn() {
        http.get().uri("/api/demo").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.enabled").isEqualTo(true);
    }

    @Test
    void oneButtonLogsIntoTheDemoAccountWithoutAPassword() {
        String session = demoLogin();

        http.get().uri("/api/me").cookie(SESSION_COOKIE, session).exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.username").isEqualTo("demo")
                .jsonPath("$.role").isEqualTo("USER")
                .jsonPath("$.demo").isEqualTo(true);
    }

    // DEFAULT_NOW is 2026-01-15T00:00Z = 2026-01-15 09:00 in Korea.

    @Test
    void theDemoAccountStartsWithWeeksOfSyntheticReadingsSomeWithPhotos() {
        String session = demoLogin();

        List<Day> days = new ArrayList<>();
        days.addAll(calendar(session, "2025-12"));
        days.addAll(calendar(session, "2026-01"));

        assertThat(days).allSatisfy(d -> assertThat(d.date()).isBetween(LocalDate.of(2025, 12, 1), LocalDate.of(2026, 1, 15)));
        assertThat(days.stream().filter(d -> d.date().isAfter(LocalDate.of(2026, 1, 15).minusWeeks(4)))).hasSizeGreaterThan(20);
        assertThat(days.stream().mapToInt(Day::readingCount).sum()).isGreaterThan(40);
        List<Long> thumbnails = days.stream().map(Day::thumbnailPhotoId).filter(id -> id != null).toList();
        assertThat(thumbnails).hasSizeGreaterThan(5);

        byte[] thumbnail = http.get().uri("/api/photos/{id}/thumbnail", thumbnails.getFirst())
                .cookie(SESSION_COOKIE, session).exchange()
                .expectStatus().isOk()
                .expectHeader().contentType(MediaType.IMAGE_JPEG)
                .expectBody(byte[].class).returnResult().getResponseBody();
        assertThat(SyntheticPhotos.decode(thumbnail).getWidth()).isPositive();
    }

    @Test
    void theChartShowsTheSyntheticReadingsWithPlausibleValuesAndNoneInTheFuture() {
        String session = demoLogin();

        Chart chart = http.get().uri("/api/chart?days=28").cookie(SESSION_COOKIE, session).exchange()
                .expectStatus().isOk()
                .expectBody(Chart.class).returnResult().getResponseBody();

        assertThat(chart.points()).hasSizeGreaterThan(30);
        assertThat(chart.points()).allSatisfy(p -> {
            assertThat(p.spo2()).isBetween(85, 100);
            assertThat(p.pulse()).isBetween(50, 130);
            assertThat(p.measuredAt()).isBefore(clock.instant());
        });
    }

    @Test
    void theDemoAccountCanHaveTenPhotosReadADay() {
        String session = demoLogin();
        for (int i = 0; i < 10; i++) {
            assertThat(upload(session).status()).isEqualTo("RECOGNIZED");
        }

        uploadRefused(session); // a visitor cannot keep storing photos once the readings are used up
        assertThat(recognizer.calls()).isEqualTo(10);
    }

    @Test
    void theDemoAccountCannotUseAdminFeatures() {
        String session = demoLogin();

        http.get().uri("/api/admin/accounts").cookie(SESSION_COOKIE, session).exchange()
                .expectStatus().isForbidden();
        http.post().uri("/api/admin/demo/reset").cookie(SESSION_COOKIE, session).exchange()
                .expectStatus().isForbidden();
    }

    @Test
    void nobodyCanLogIntoTheDemoAccountWithAPassword() {
        demoLogin();

        http.post().uri("/api/login").contentType(MediaType.APPLICATION_JSON)
                .body(new LoginBody("demo", ""))
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void anAdminResetPutsBackTheStartingDataWhateverVisitorsChanged() {
        String session = demoLogin();
        List<Map<String, Object>> before = todaysReadings(session);
        assertThat(before).isNotEmpty();
        for (var reading : before) {
            http.delete().uri("/api/readings/{id}", reading.get("id")).cookie(SESSION_COOKIE, session).exchange()
                    .expectStatus().is2xxSuccessful();
        }
        http.post().uri("/api/readings").cookie(SESSION_COOKIE, session)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("measuredAt", "2026-01-15T08:30:00+09:00", "spo2", 99, "pulse", 61))
                .exchange()
                .expectStatus().isCreated();

        http.post().uri("/api/admin/demo/reset").cookie(SESSION_COOKIE, loginAsAdmin()).exchange()
                .expectStatus().isNoContent();

        List<Map<String, Object>> after = todaysReadings(session); // visitors stay logged in
        assertThat(after).extracting(r -> r.get("measuredAt")).isEqualTo(before.stream().map(r -> r.get("measuredAt")).toList());
        assertThat(after).extracting(r -> r.get("spo2")).isEqualTo(before.stream().map(r -> r.get("spo2")).toList());
    }

    @Test
    void aResetLaterMovesTheSyntheticReadingsUpToTheNewToday() {
        String session = demoLogin();
        clock.advance(Duration.ofDays(60)); // 2026-03-16 in Korea

        http.post().uri("/api/admin/demo/reset").cookie(SESSION_COOKIE, loginAsAdmin()).exchange()
                .expectStatus().isNoContent();

        assertThat(calendar(session, "2026-03")).hasSizeGreaterThan(10);
        assertThat(calendar(session, "2026-01")).isEmpty();
    }

    @Test
    void aResetDoesNotGiveBackTodaysUsedRecognitions() {
        String session = demoLogin();
        for (int i = 0; i < 10; i++) {
            upload(session);
        }

        http.post().uri("/api/admin/demo/reset").cookie(SESSION_COOKIE, loginAsAdmin()).exchange()
                .expectStatus().isNoContent();

        uploadRefused(session);
    }

    private void uploadRefused(String session) {
        var parts = new LinkedMultiValueMap<String, Object>();
        parts.add("photo", new ByteArrayResource(SyntheticPhotos.jpeg(600, 400)) {
            @Override
            public String getFilename() {
                return "synthetic.jpg";
            }
        });
        http.post().uri("/api/photos").cookie(SESSION_COOKIE, session)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(parts)
                .exchange()
                .expectStatus().isEqualTo(429);
    }

    record Uploaded(long photoId, String status) {}

    private Uploaded upload(String session) {
        var parts = new LinkedMultiValueMap<String, Object>();
        parts.add("photo", new ByteArrayResource(SyntheticPhotos.jpeg(600, 400)) {
            @Override
            public String getFilename() {
                return "synthetic.jpg";
            }
        });
        return http.post().uri("/api/photos").cookie(SESSION_COOKIE, session)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(parts)
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Uploaded.class).returnResult().getResponseBody();
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> todaysReadings(String session) {
        return http.get().uri("/api/readings").cookie(SESSION_COOKIE, session).exchange()
                .expectStatus().isOk()
                .expectBody(List.class).returnResult().getResponseBody();
    }

    record Day(LocalDate date, int readingCount, Long thumbnailPhotoId) {}

    record Month(List<Day> days) {}

    record Point(Instant measuredAt, int spo2, int pulse) {}

    record Chart(List<Point> points) {}

    private List<Day> calendar(String session, String month) {
        return http.get().uri("/api/calendar?month=" + month).cookie(SESSION_COOKIE, session).exchange()
                .expectStatus().isOk()
                .expectBody(Month.class).returnResult().getResponseBody().days();
    }

    private String demoLogin() {
        var result = http.post().uri("/api/demo/login").exchange()
                .expectStatus().isNoContent()
                .returnResult();
        return sessionCookieFrom(result.getResponseHeaders());
    }
}
