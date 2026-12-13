package com.myoxylog.auth;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient.ResponseSpec;

import com.myoxylog.support.IntegrationTest;

class LoginLockoutTest extends IntegrationTest {

    private static final String WRONG = "not-the-password";

    @Test
    void fiveWrongPasswordsInARowLockTheAccountEvenForTheRightPassword() {
        failLogins(ADMIN_USERNAME, 5);

        attempt(ADMIN_USERNAME, ADMIN_PASSWORD)
                .expectStatus().isEqualTo(429)
                .expectHeader().doesNotExist("Set-Cookie");
    }

    @Test
    void lockedMessageSaysInPlainKoreanWhenToTryAgain() {
        // default test clock: 2026-01-15 09:00 Korea time
        failLogins(ADMIN_USERNAME, 5);

        attempt(ADMIN_USERNAME, ADMIN_PASSWORD)
                .expectBody().jsonPath("$.message")
                .isEqualTo("비밀번호를 여러 번 틀려서 잠시 막아 두었어요. 오전 9시 15분부터 다시 할 수 있어요.");
    }

    @Test
    void retryTimeIsRoundedUpToTheMinuteSoTheUserNeverTriesTooEarly() {
        clock.setInstant(Instant.parse("2026-01-15T05:00:30Z")); // 14:00:30 Korea time
        failLogins(ADMIN_USERNAME, 5);

        attempt(ADMIN_USERNAME, ADMIN_PASSWORD)
                .expectBody().jsonPath("$.message")
                .isEqualTo("비밀번호를 여러 번 틀려서 잠시 막아 두었어요. 오후 2시 16분부터 다시 할 수 있어요.");
    }

    @Test
    void lockEndingAfterMidnightSaysTomorrow() {
        clock.setInstant(Instant.parse("2026-01-15T14:50:00Z")); // 23:50 Korea time
        failLogins(ADMIN_USERNAME, 5);

        attempt(ADMIN_USERNAME, ADMIN_PASSWORD)
                .expectBody().jsonPath("$.message")
                .isEqualTo("비밀번호를 여러 번 틀려서 잠시 막아 두었어요. 내일 오전 12시 5분부터 다시 할 수 있어요.");
    }

    @Test
    void lockLastsFifteenMinutesThenTheRightPasswordWorksAgain() {
        failLogins(ADMIN_USERNAME, 5);

        clock.advance(Duration.ofMinutes(15).minusSeconds(1));
        attempt(ADMIN_USERNAME, ADMIN_PASSWORD).expectStatus().isEqualTo(429);

        clock.advance(Duration.ofSeconds(1));
        login(ADMIN_USERNAME, ADMIN_PASSWORD);
    }

    @Test
    void afterTheLockEndsTheUserGetsFiveFreshTries() {
        failLogins(ADMIN_USERNAME, 5);
        clock.advance(Duration.ofMinutes(15));

        failLogins(ADMIN_USERNAME, 4);

        login(ADMIN_USERNAME, ADMIN_PASSWORD);
    }

    @Test
    void fourWrongPasswordsDoNotLock() {
        failLogins(ADMIN_USERNAME, 4);

        login(ADMIN_USERNAME, ADMIN_PASSWORD);
    }

    @Test
    void successfulLoginResetsTheFailureCount() {
        failLogins(ADMIN_USERNAME, 4);
        login(ADMIN_USERNAME, ADMIN_PASSWORD);

        failLogins(ADMIN_USERNAME, 4);

        login(ADMIN_USERNAME, ADMIN_PASSWORD);
    }

    @Test
    void lockingOneAccountDoesNotAffectAnother() {
        failLogins("someone-else", 5);

        login(ADMIN_USERNAME, ADMIN_PASSWORD);
    }

    @Test
    void unknownUsernameLocksExactlyLikeARealOneSoNobodyCanTellWhichAccountsExist() {
        failLogins("nobody", 4);
        attempt("nobody", WRONG)
                .expectStatus().isEqualTo(429)
                .expectBody().jsonPath("$.message")
                .isEqualTo("비밀번호를 여러 번 틀려서 잠시 막아 두었어요. 오전 9시 15분부터 다시 할 수 있어요.");

        failLogins(ADMIN_USERNAME, 4);
        attempt(ADMIN_USERNAME, WRONG)
                .expectStatus().isEqualTo(429)
                .expectBody().jsonPath("$.message")
                .isEqualTo("비밀번호를 여러 번 틀려서 잠시 막아 두었어요. 오전 9시 15분부터 다시 할 수 있어요.");
    }

    @Test
    void aHugeUsernameIsJustAWrongLoginAndIsNotTracked() {
        String huge = "a".repeat(65);
        for (int i = 0; i < 6; i++) {
            attempt(huge, WRONG)
                    .expectStatus().isUnauthorized()
                    .expectBody().jsonPath("$.message").isEqualTo(AuthController.WRONG_CREDENTIALS);
        }
    }

    @Test
    void aHugePasswordIsJustAWrongLoginAndDoesNotLockTheAccount() {
        for (int i = 0; i < 6; i++) {
            attempt(ADMIN_USERNAME, "p".repeat(201))
                    .expectStatus().isUnauthorized()
                    .expectBody().jsonPath("$.message").isEqualTo(AuthController.WRONG_CREDENTIALS);
        }

        login(ADMIN_USERNAME, ADMIN_PASSWORD);
    }

    @Test
    void wrongTriesFromLongAgoAreForgotten() {
        failLogins("nobody", 4);
        clock.advance(Duration.ofDays(1).plusMinutes(1));
        failureCleanup.removeOld();

        attempt("nobody", WRONG).expectStatus().isUnauthorized(); // would be the 5th, locking it
    }

    @Test
    void recentWrongTriesAreKept() {
        failLogins("nobody", 4);
        clock.advance(Duration.ofHours(23));
        failureCleanup.removeOld();

        attempt("nobody", WRONG).expectStatus().isEqualTo(429);
    }

    @org.springframework.beans.factory.annotation.Autowired
    LoginFailureCleanup failureCleanup;

    private void failLogins(String username, int times) {
        for (int i = 0; i < times; i++) {
            attempt(username, WRONG);
        }
    }

    private ResponseSpec attempt(String username, String password) {
        return http.post().uri("/api/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new LoginBody(username, password))
                .exchange();
    }
}
