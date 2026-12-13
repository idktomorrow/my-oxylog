package com.myoxylog.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import com.myoxylog.support.IntegrationTest;

/**
 * Another website must not be able to make a visitor's browser change anything here (CSRF), e.g. a
 * hidden form that logs the mother's phone into the demo account or saves a reading.
 */
class CrossSiteRequestTest extends IntegrationTest {

    @LocalServerPort
    private int port;

    @Test
    void aCrossSiteFormCannotLogTheBrowserIntoTheDemo() {
        http.post().uri("/api/demo/login")
                .header("Sec-Fetch-Site", "cross-site")
                .header("Origin", "https://evil.example")
                .exchange()
                .expectStatus().isForbidden()
                .expectHeader().doesNotExist("Set-Cookie");
    }

    @Test
    void aRequestFromAnotherOriginCannotSaveAReading() {
        String session = loginAsAdmin();

        http.post().uri("/api/readings").cookie(SESSION_COOKIE, session)
                .header("Origin", "https://evil.example")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("measuredAt", "2026-01-15T08:30:00+09:00", "spo2", 97, "pulse", 70))
                .exchange()
                .expectStatus().isForbidden();

        http.get().uri("/api/readings?date=2026-01-15").cookie(SESSION_COOKIE, session).exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.length()").isEqualTo(0);
    }

    @Test
    void aSameSiteButDifferentOriginRequestIsRefusedToo() {
        String session = loginAsAdmin();

        http.post().uri("/api/logout").cookie(SESSION_COOKIE, session)
                .header("Sec-Fetch-Site", "same-site")
                .exchange()
                .expectStatus().isForbidden();
    }

    @Test
    void theAppItselfStillWorks() {
        String session = loginAsAdmin();

        http.post().uri("/api/readings").cookie(SESSION_COOKIE, session)
                .header("Sec-Fetch-Site", "same-origin")
                .header("Origin", "http://localhost:" + port)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("measuredAt", "2026-01-15T08:30:00+09:00", "spo2", 97, "pulse", 70))
                .exchange()
                .expectStatus().isCreated();
    }

    @Test
    void readingIsNotBlockedEvenFromAnotherSite() {
        // Plain page loads and links from elsewhere must keep working; only changes are refused.
        http.get().uri("/api/demo")
                .header("Sec-Fetch-Site", "cross-site")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void theDemoButtonDoesNotReplaceARealLogin() {
        String session = loginAsAdmin();

        var result = http.post().uri("/api/demo/login").cookie(SESSION_COOKIE, session)
                .exchange()
                .expectStatus().isEqualTo(409)
                .returnResult();
        assertThat(result.getResponseHeaders().getOrEmpty(HttpHeaders.SET_COOKIE))
                .filteredOn(c -> c.startsWith(SESSION_COOKIE + "="))
                .allSatisfy(c -> assertThat(c).startsWith(SESSION_COOKIE + "=" + session + ";"));

        http.get().uri("/api/me").cookie(SESSION_COOKIE, session).exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.username").isEqualTo(ADMIN_USERNAME);
    }
}
