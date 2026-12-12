package com.myoxylog.auth;

import org.junit.jupiter.api.Test;

import com.myoxylog.support.IntegrationTest;

class LoginTest extends IntegrationTest {

    @Test
    void adminCanLogInAndSeeWhoTheyAre() {
        String session = loginAsAdmin();

        http.get().uri("/api/me")
                .cookie(SESSION_COOKIE, session)
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.username").isEqualTo(ADMIN_USERNAME);
    }
}
