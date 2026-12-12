package com.myoxylog.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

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

    @Test
    void wrongPasswordIsRejectedWithPlainKoreanMessage() {
        http.post().uri("/api/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new LoginBody(ADMIN_USERNAME, "not-the-password"))
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().doesNotExist(HttpHeaders.SET_COOKIE)
                .expectBody().jsonPath("$.message").isEqualTo("아이디나 비밀번호가 맞지 않아요. 다시 확인해 주세요.");
    }

    @Test
    void unknownUsernameGetsTheSameMessageAsWrongPassword() {
        http.post().uri("/api/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new LoginBody("nobody", ADMIN_PASSWORD))
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody().jsonPath("$.message").isEqualTo("아이디나 비밀번호가 맞지 않아요. 다시 확인해 주세요.");
    }

    @Test
    void apiRequiresLogin() {
        http.get().uri("/api/me")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void loginCookieIsHttpOnlyAndKeptForNinetyDays() {
        var result = http.post().uri("/api/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new LoginBody(ADMIN_USERNAME, ADMIN_PASSWORD))
                .exchange()
                .expectStatus().isNoContent()
                .returnResult();

        String setCookie = result.getResponseHeaders().getFirst(HttpHeaders.SET_COOKIE);
        assertThat(setCookie)
                .startsWith(SESSION_COOKIE + "=")
                .contains("HttpOnly")
                .contains("Max-Age=7776000") // 90 days
                .contains("SameSite=Lax");
    }
}
