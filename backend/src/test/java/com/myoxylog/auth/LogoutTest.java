package com.myoxylog.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import com.myoxylog.support.IntegrationTest;

class LogoutTest extends IntegrationTest {

    @Test
    void afterLogoutTheOldLoginNoLongerWorks() {
        String session = loginAsAdmin();

        var result = http.post().uri("/api/logout").cookie(SESSION_COOKIE, session)
                .exchange()
                .expectStatus().isNoContent()
                .returnResult();
        assertThat(result.getResponseHeaders().getFirst(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");

        http.get().uri("/api/me").cookie(SESSION_COOKIE, session)
                .exchange()
                .expectStatus().isUnauthorized();
    }
}
