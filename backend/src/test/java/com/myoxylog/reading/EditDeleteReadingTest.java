package com.myoxylog.reading;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.client.RestTestClient;

import com.myoxylog.account.AccountRepository;
import com.myoxylog.account.Role;
import com.myoxylog.support.IntegrationTest;

/** Fixing (고치기) and deleting (지우기) a saved reading. All values are synthetic. */
class EditDeleteReadingTest extends IntegrationTest {

    // DEFAULT_NOW is 2026-01-15T00:00Z = 2026-01-15 09:00 in Korea.

    @Test
    void ownerCanFixEveryItemOfAReading() {
        String session = createUserAndLogIn("synthetic-user");
        long id = createReading(session, reading("2026-01-15T08:30:00+09:00", 95, 72, 3.4));

        var fixed = reading("2026-01-15T08:00:00+09:00", 92, 88, 1.1);
        fixed.put("activity", "AFTER_WAKING");
        fixed.put("breathlessness", "MODERATE");
        fixed.put("oxygenInUse", false);
        update(session, id, fixed)
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.id").isEqualTo(id)
                .jsonPath("$.spo2").isEqualTo(92);

        today(session)
                .expectBody()
                .jsonPath("$.length()").isEqualTo(1)
                .jsonPath("$[0].id").isEqualTo(id)
                .jsonPath("$[0].measuredAt").isEqualTo("2026-01-14T23:00:00Z")
                .jsonPath("$[0].spo2").isEqualTo(92)
                .jsonPath("$[0].pulse").isEqualTo(88)
                .jsonPath("$[0].pi").isEqualTo(1.1)
                .jsonPath("$[0].activity").isEqualTo("AFTER_WAKING")
                .jsonPath("$[0].breathlessness").isEqualTo("MODERATE")
                .jsonPath("$[0].oxygenInUse").isEqualTo(false);
    }

    @Test
    void anotherUserAndTheAdminCannotFixSomeonesReadingAndCannotTellItExists() {
        String owner = createUserAndLogIn("synthetic-owner");
        String other = createUserAndLogIn("synthetic-other");
        String admin = loginAsAdmin();
        long id = createReading(owner, reading("2026-01-15T08:30:00+09:00", 95, 72, null));
        long missingId = id + 1000;

        for (String intruder : new String[] {other, admin}) {
            update(intruder, id, reading("2026-01-15T08:30:00+09:00", 50, 50, null))
                    .expectStatus().isNotFound()
                    .expectBody().jsonPath("$.message").isEqualTo(NOT_FOUND_MESSAGE);
        }
        update(owner, missingId, reading("2026-01-15T08:30:00+09:00", 50, 50, null))
                .expectStatus().isNotFound()
                .expectBody().jsonPath("$.message").isEqualTo(NOT_FOUND_MESSAGE);

        today(owner)
                .expectBody()
                .jsonPath("$[0].spo2").isEqualTo(95)
                .jsonPath("$[0].pulse").isEqualTo(72);
    }

    @Test
    void aFixWithANonsensicalValueIsNotSavedAndExplainedPlainly() {
        String session = createUserAndLogIn("synthetic-user");
        long id = createReading(session, reading("2026-01-15T08:30:00+09:00", 95, 72, null));

        update(session, id, reading("2026-01-15T08:30:00+09:00", 95, 0, null))
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.message").isEqualTo("맥박은 1에서 300 사이 숫자로 넣어 주세요.");
        update(session, id, reading("2026-01-15T09:10:00+09:00", 95, 72, null))
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.message").isEqualTo("측정 시각이 지금보다 뒤예요. 시각을 다시 확인해 주세요.");

        today(session).expectBody().jsonPath("$[0].pulse").isEqualTo(72);
    }

    @Test
    void ownerCanDeleteAReading() {
        String session = createUserAndLogIn("synthetic-user");
        long kept = createReading(session, reading("2026-01-15T08:00:00+09:00", 96, 70, null));
        long deleted = createReading(session, reading("2026-01-15T08:30:00+09:00", 95, 72, null));

        delete(session, deleted).expectStatus().isNoContent();

        today(session)
                .expectBody()
                .jsonPath("$.length()").isEqualTo(1)
                .jsonPath("$[0].id").isEqualTo(kept);
        delete(session, deleted)
                .expectStatus().isNotFound()
                .expectBody().jsonPath("$.message").isEqualTo(NOT_FOUND_MESSAGE);
    }

    @Test
    void anotherUserAndTheAdminCannotDeleteSomeonesReadingAndCannotTellItExists() {
        String owner = createUserAndLogIn("synthetic-owner");
        String other = createUserAndLogIn("synthetic-other");
        String admin = loginAsAdmin();
        long id = createReading(owner, reading("2026-01-15T08:30:00+09:00", 95, 72, null));

        for (String intruder : new String[] {other, admin}) {
            delete(intruder, id)
                    .expectStatus().isNotFound()
                    .expectBody().jsonPath("$.message").isEqualTo(NOT_FOUND_MESSAGE);
        }

        today(owner).expectBody().jsonPath("$.length()").isEqualTo(1);
    }

    @Test
    void aMemoCanBeAddedChangedAndRemovedWhenFixing() {
        String owner = createUserAndLogIn("synthetic-owner");
        long id = createReading(owner, reading("2026-01-15T08:30:00+09:00", 95, 72, null));

        var withMemo = reading("2026-01-15T08:30:00+09:00", 95, 72, null);
        withMemo.put("memo", "약 먹고 30분");
        update(owner, id, withMemo).expectStatus().isOk().expectBody().jsonPath("$.memo").isEqualTo("약 먹고 30분");

        update(owner, id, reading("2026-01-15T08:30:00+09:00", 95, 72, null))
                .expectStatus().isOk().expectBody().jsonPath("$.memo").isEmpty();
    }

    @Test
    void fixingAndDeletingNeedLogin() {
        String owner = createUserAndLogIn("synthetic-owner");
        long id = createReading(owner, reading("2026-01-15T08:30:00+09:00", 95, 72, null));

        http.put().uri("/api/readings/{id}", id)
                .contentType(MediaType.APPLICATION_JSON)
                .body(reading("2026-01-15T08:30:00+09:00", 50, 50, null))
                .exchange()
                .expectStatus().isUnauthorized();
        http.delete().uri("/api/readings/{id}", id).exchange().expectStatus().isUnauthorized();

        today(owner)
                .expectBody()
                .jsonPath("$.length()").isEqualTo(1)
                .jsonPath("$[0].spo2").isEqualTo(95);
    }

    // ---- helpers ----

    static final String NOT_FOUND_MESSAGE = "이 기록을 찾을 수 없어요. 이미 지웠을 수 있어요.";

    @Autowired
    AccountRepository accounts;

    @Autowired
    PasswordEncoder passwordEncoder;

    /** Test setup only: there is no account-creation API yet, so seed a plain user directly. */
    String createUserAndLogIn(String username) {
        String password = username + "-password";
        accounts.insert(username, passwordEncoder.encode(password), Role.USER, clock.instant());
        return login(username, password);
    }

    static Map<String, Object> reading(String measuredAt, Integer spo2, Integer pulse, Double pi) {
        var body = new LinkedHashMap<String, Object>();
        body.put("measuredAt", measuredAt);
        body.put("spo2", spo2);
        body.put("pulse", pulse);
        body.put("pi", pi);
        return body;
    }

    long createReading(String session, Map<String, Object> body) {
        Number id = http.post().uri("/api/readings")
                .cookie(SESSION_COOKIE, session)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange()
                .expectStatus().isCreated()
                .expectBody(ReadingId.class)
                .returnResult().getResponseBody().id();
        return id.longValue();
    }

    record ReadingId(Long id) {}

    RestTestClient.ResponseSpec update(String session, long id, Map<String, Object> body) {
        return http.put().uri("/api/readings/{id}", id)
                .cookie(SESSION_COOKIE, session)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange();
    }

    RestTestClient.ResponseSpec delete(String session, long id) {
        return http.delete().uri("/api/readings/{id}", id)
                .cookie(SESSION_COOKIE, session)
                .exchange();
    }

    RestTestClient.ResponseSpec today(String session) {
        return http.get().uri("/api/readings")
                .cookie(SESSION_COOKIE, session)
                .exchange();
    }
}
