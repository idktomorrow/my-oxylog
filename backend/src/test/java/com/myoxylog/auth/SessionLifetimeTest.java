package com.myoxylog.auth;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import com.myoxylog.support.IntegrationTest;

/** Login lasts 90 days after the last use and is extended on every use. */
class SessionLifetimeTest extends IntegrationTest {

    @Test
    void loginStillWorksJustBeforeNinetyDaysWithoutUse() {
        String session = loginAsAdmin();

        clock.advance(Duration.ofDays(90).minusMinutes(1));

        http.get().uri("/api/me").cookie(SESSION_COOKIE, session)
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void loginEndsAfterNinetyDaysWithoutUse() {
        String session = loginAsAdmin();

        clock.advance(Duration.ofDays(90).plusMinutes(1));

        http.get().uri("/api/me").cookie(SESSION_COOKIE, session)
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void eachUseExtendsLoginByAnotherNinetyDays() {
        String session = loginAsAdmin();

        clock.advance(Duration.ofDays(80));
        http.get().uri("/api/me").cookie(SESSION_COOKIE, session)
                .exchange()
                .expectStatus().isOk();

        clock.advance(Duration.ofDays(80)); // 160 days after login, 80 since last use
        http.get().uri("/api/me").cookie(SESSION_COOKIE, session)
                .exchange()
                .expectStatus().isOk();
    }
}
