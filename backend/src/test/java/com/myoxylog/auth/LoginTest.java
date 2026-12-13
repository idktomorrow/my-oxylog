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
    void anUnknownUsernameTakesAboutAsLongAsAWrongPasswordSoNobodyCanTellWhichNamesExist() {
        long known = medianFailureNanos(i -> ADMIN_USERNAME);           // 3 tries: stays under the lockout
        long unknown = medianFailureNanos(i -> "nobody-" + i);

        // Checking a password (bcrypt) dominates; skipping it for unknown names is what this catches.
        assertThat(unknown).isGreaterThan(known / 3);
    }

    private long medianFailureNanos(java.util.function.IntFunction<String> username) {
        long[] times = new long[3];
        for (int i = 0; i < times.length; i++) {
            long start = System.nanoTime();
            http.post().uri("/api/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new LoginBody(username.apply(i), "not-the-password"))
                    .exchange()
                    .expectStatus().isUnauthorized();
            times[i] = System.nanoTime() - start;
        }
        java.util.Arrays.sort(times);
        return times[1];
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
