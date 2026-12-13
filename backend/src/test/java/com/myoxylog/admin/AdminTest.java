package com.myoxylog.admin;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.client.RestTestClient;

import com.myoxylog.account.AccountRepository;
import com.myoxylog.account.Role;
import com.myoxylog.support.IntegrationTest;

/** Admin features (ADR-0004): accounts, password reset, read-only view of managed accounts. Synthetic data only. */
class AdminTest extends IntegrationTest {

    record NewAccount(String username, String password) {}

    record NewPassword(String password) {}

    @Autowired
    AccountRepository accounts;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Test
    void adminCreatesAnAccountThatCanLogIn() {
        String admin = loginAsAdmin();

        createAccount(admin, "synthetic-mom", "mom-password-1")
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.id").isNotEmpty()
                .jsonPath("$.username").isEqualTo("synthetic-mom");

        String mom = login("synthetic-mom", "mom-password-1");
        http.get().uri("/api/me").cookie(SESSION_COOKIE, mom).exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.username").isEqualTo("synthetic-mom")
                .jsonPath("$.role").isEqualTo("USER");
    }

    @Test
    void adminListsOnlyTheAccountsTheyCreated() {
        String admin = loginAsAdmin();
        createAccount(admin, "synthetic-mom", "mom-password-1").expectStatus().isCreated();
        createAccount(admin, "synthetic-dad", "dad-password-1").expectStatus().isCreated();
        String otherAdmin = secondAdmin();
        createAccount(otherAdmin, "synthetic-neighbor", "neighbor-password").expectStatus().isCreated();

        http.get().uri("/api/admin/accounts").cookie(SESSION_COOKIE, admin).exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.length()").isEqualTo(2)
                .jsonPath("$[0].username").isEqualTo("synthetic-dad")
                .jsonPath("$[1].username").isEqualTo("synthetic-mom");
    }

    @Test
    void passwordResetReplacesThePasswordAndLogsOutOtherDevices() {
        String admin = loginAsAdmin();
        long momId = createdId(createAccount(admin, "synthetic-mom", "mom-password-1"));
        String momsOldPhone = login("synthetic-mom", "mom-password-1");

        resetPassword(admin, momId, "mom-password-2").expectStatus().isNoContent();

        http.get().uri("/api/me").cookie(SESSION_COOKIE, momsOldPhone).exchange().expectStatus().isUnauthorized();
        http.post().uri("/api/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new LoginBody("synthetic-mom", "mom-password-1"))
                .exchange()
                .expectStatus().isUnauthorized();
        login("synthetic-mom", "mom-password-2");
    }

    @Test
    void passwordResetLiftsALoginLockout() {
        String admin = loginAsAdmin();
        long momId = createdId(createAccount(admin, "synthetic-mom", "mom-password-1"));
        for (int i = 0; i < 5; i++) {
            http.post().uri("/api/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new LoginBody("synthetic-mom", "forgotten-" + i))
                    .exchange();
        }

        resetPassword(admin, momId, "mom-password-2").expectStatus().isNoContent();

        login("synthetic-mom", "mom-password-2");
    }

    @Test
    void passwordResetNeedsAtLeast8Characters() {
        String admin = loginAsAdmin();
        long momId = createdId(createAccount(admin, "synthetic-mom", "mom-password-1"));

        resetPassword(admin, momId, "short")
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.message").isEqualTo("비밀번호는 8글자 이상으로 정해 주세요.");
        login("synthetic-mom", "mom-password-1");
    }

    @Test
    void adminCanResetOnlyAccountsTheyCreated() {
        String admin = loginAsAdmin();
        long neighborId = createdId(createAccount(secondAdmin(), "synthetic-neighbor", "neighbor-password"));
        long secondAdminId = accounts.findByUsername("synthetic-admin-2").orElseThrow().id();

        resetPassword(admin, neighborId, "taken-over-1").expectStatus().isNotFound();
        resetPassword(admin, secondAdminId, "taken-over-1").expectStatus().isNotFound();
        resetPassword(admin, 999_999, "taken-over-1").expectStatus().isNotFound();

        login("synthetic-neighbor", "neighbor-password");
        login("synthetic-admin-2", "admin-2-password");
    }

    @Test
    void aRegularUserCannotResetPasswords() {
        String admin = loginAsAdmin();
        createAccount(admin, "synthetic-mom", "mom-password-1").expectStatus().isCreated();
        long dadId = createdId(createAccount(admin, "synthetic-dad", "dad-password-1"));
        String mom = login("synthetic-mom", "mom-password-1");

        resetPassword(mom, dadId, "taken-over-1").expectStatus().isForbidden();

        login("synthetic-dad", "dad-password-1");
    }

    // DEFAULT_NOW is 2026-01-15T00:00Z = 2026-01-15 09:00 in Korea.

    @Test
    void adminSeesTheReadingsOfAnAccountTheyCreated() {
        String admin = loginAsAdmin();
        long momId = createdId(createAccount(admin, "synthetic-mom", "mom-password-1"));
        String mom = login("synthetic-mom", "mom-password-1");
        saveReading(mom, "2026-01-15T08:30:00+09:00", 95, 72);
        saveReading(mom, "2026-01-15T07:10:00+09:00", 93, 80);
        saveReading(mom, "2026-01-14T21:00:00+09:00", 96, 70);

        managedReadings(admin, momId, "2026-01-15")
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.length()").isEqualTo(2)
                .jsonPath("$[0].measuredAt").isEqualTo("2026-01-14T22:10:00Z")
                .jsonPath("$[0].spo2").isEqualTo(93)
                .jsonPath("$[1].spo2").isEqualTo(95);
        managedReadings(admin, momId, "2026-01-14")
                .expectBody().jsonPath("$.length()").isEqualTo(1).jsonPath("$[0].pulse").isEqualTo(70);
    }

    @Test
    void withoutADateTheAdminSeesTodayInKoreanTime() {
        String admin = loginAsAdmin();
        long momId = createdId(createAccount(admin, "synthetic-mom", "mom-password-1"));
        saveReading(login("synthetic-mom", "mom-password-1"), "2026-01-15T08:30:00+09:00", 95, 72);

        http.get().uri("/api/admin/accounts/{id}/readings", momId).cookie(SESSION_COOKIE, admin).exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.length()").isEqualTo(1);
    }

    @Test
    void adminCannotSeeReadingsOfAccountsTheyDidNotCreate() {
        String admin = loginAsAdmin();
        long neighborId = createdId(createAccount(secondAdmin(), "synthetic-neighbor", "neighbor-password"));
        saveReading(login("synthetic-neighbor", "neighbor-password"), "2026-01-15T08:30:00+09:00", 95, 72);

        managedReadings(admin, neighborId, "2026-01-15").expectStatus().isNotFound();
    }

    @Test
    void aRegularUserCannotSeeOtherAccountsReadings() {
        String admin = loginAsAdmin();
        createAccount(admin, "synthetic-mom", "mom-password-1").expectStatus().isCreated();
        long dadId = createdId(createAccount(admin, "synthetic-dad", "dad-password-1"));
        saveReading(login("synthetic-dad", "dad-password-1"), "2026-01-15T08:30:00+09:00", 95, 72);

        managedReadings(login("synthetic-mom", "mom-password-1"), dadId, "2026-01-15").expectStatus().isForbidden();
    }

    @Test
    void adminCannotAddOrChangeReadingsOfAManagedAccount() {
        String admin = loginAsAdmin();
        long momId = createdId(createAccount(admin, "synthetic-mom", "mom-password-1"));
        saveReading(login("synthetic-mom", "mom-password-1"), "2026-01-15T08:30:00+09:00", 95, 72);
        var change = reading("2026-01-15T08:30:00+09:00", 80, 72);

        http.post().uri("/api/admin/accounts/{id}/readings", momId).cookie(SESSION_COOKIE, admin)
                .contentType(MediaType.APPLICATION_JSON).body(change).exchange()
                .expectStatus().isEqualTo(405);
        http.put().uri("/api/admin/accounts/{id}/readings", momId).cookie(SESSION_COOKIE, admin)
                .contentType(MediaType.APPLICATION_JSON).body(change).exchange()
                .expectStatus().isEqualTo(405);
        http.delete().uri("/api/admin/accounts/{id}/readings", momId).cookie(SESSION_COOKIE, admin).exchange()
                .expectStatus().isEqualTo(405);

        managedReadings(admin, momId, "2026-01-15")
                .expectBody().jsonPath("$.length()").isEqualTo(1).jsonPath("$[0].spo2").isEqualTo(95);
    }

    @Test
    void aTakenUsernameIsRefusedPlainly() {
        String admin = loginAsAdmin();
        createAccount(admin, "synthetic-mom", "mom-password-1").expectStatus().isCreated();

        createAccount(admin, "synthetic-mom", "other-password-2")
                .expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.message").isEqualTo("이미 있는 아이디예요. 다른 아이디를 써 주세요.");

        login("synthetic-mom", "mom-password-1"); // the first account is untouched
    }

    @Test
    void usernameIsRequiredAndPasswordNeedsAtLeast8Characters() {
        String admin = loginAsAdmin();

        createAccount(admin, "  ", "mom-password-1")
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.message").isEqualTo("아이디를 입력해 주세요.");
        createAccount(admin, "synthetic-mom", "1234567")
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.message").isEqualTo("비밀번호는 8글자 이상으로 정해 주세요.");
        createAccount(admin, "synthetic-mom", null).expectStatus().isBadRequest();
    }

    @Test
    void aRegularUserCannotCreateAccounts() {
        createAccount(loginAsAdmin(), "synthetic-mom", "mom-password-1").expectStatus().isCreated();
        String mom = login("synthetic-mom", "mom-password-1");

        createAccount(mom, "synthetic-stranger", "stranger-password").expectStatus().isForbidden();

        http.post().uri("/api/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new LoginBody("synthetic-stranger", "stranger-password"))
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void withoutLoginTheAdminApiIsClosed() {
        http.post().uri("/api/admin/accounts")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new NewAccount("synthetic-stranger", "stranger-password"))
                .exchange()
                .expectStatus().isUnauthorized();
    }

    /** A second, synthetic admin (there is no API for creating admins). Returns its session. */
    private String secondAdmin() {
        accounts.insert("synthetic-admin-2", passwordEncoder.encode("admin-2-password"), Role.ADMIN, clock.instant());
        return login("synthetic-admin-2", "admin-2-password");
    }

    private RestTestClient.ResponseSpec managedReadings(String session, long accountId, String date) {
        return http.get().uri("/api/admin/accounts/{id}/readings?date={date}", accountId, date)
                .cookie(SESSION_COOKIE, session)
                .exchange();
    }

    private void saveReading(String session, String measuredAt, int spo2, int pulse) {
        http.post().uri("/api/readings")
                .cookie(SESSION_COOKIE, session)
                .contentType(MediaType.APPLICATION_JSON)
                .body(reading(measuredAt, spo2, pulse))
                .exchange()
                .expectStatus().isCreated();
    }

    private static Map<String, Object> reading(String measuredAt, int spo2, int pulse) {
        return Map.of("measuredAt", measuredAt, "spo2", spo2, "pulse", pulse);
    }

    private RestTestClient.ResponseSpec resetPassword(String session, long accountId, String password) {
        return http.post().uri("/api/admin/accounts/{id}/password", accountId)
                .cookie(SESSION_COOKIE, session)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new NewPassword(password))
                .exchange();
    }

    private static long createdId(RestTestClient.ResponseSpec created) {
        return created.expectStatus().isCreated()
                .expectBody(CreatedAccount.class).returnResult().getResponseBody().id();
    }

    record CreatedAccount(long id, String username) {}

    private RestTestClient.ResponseSpec createAccount(String session, String username, String password) {
        return http.post().uri("/api/admin/accounts")
                .cookie(SESSION_COOKIE, session)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new NewAccount(username, password))
                .exchange();
    }
}
