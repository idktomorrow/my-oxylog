package com.myoxylog.reading;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.myoxylog.account.AccountRepository;
import com.myoxylog.account.Role;

import com.myoxylog.support.IntegrationTest;

/** 기록 내보내기: every reading as a CSV file. All values are synthetic. */
class ExportReadingTest extends IntegrationTest {

    @Test
    void everyReadingIsExportedOldestFirstInKoreanTime() {
        String session = loginAsAdmin();
        var later = ManualReadingTest.reading("2026-01-15T08:30:00+09:00", 95, 72, 3.4);
        later.put("activity", "AFTER_EXERCISE");
        later.put("breathlessness", "SLIGHT");
        later.put("oxygenInUse", true);
        later.put("memo", "계단 \"조금\", 올라옴");
        create(session, later);
        create(session, ManualReadingTest.reading("2026-01-10T23:50:00+09:00", 93, 88, null));

        var result = http.get().uri("/api/readings/export")
                .cookie(SESSION_COOKIE, session)
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentTypeCompatibleWith(new MediaType("text", "csv"))
                .expectBody().returnResult();

        assertThat(result.getResponseHeaders().getFirst("Content-Disposition"))
                .startsWith("attachment;")
                .contains(".csv");
        String csv = new String(result.getResponseBody(), StandardCharsets.UTF_8);
        assertThat(csv.split("\r\n")).containsExactly(
                "﻿" + ReadingCsv.HEADER,
                "2026-01-10,23:50,93,88,,,,,",
                "2026-01-15,08:30,95,72,3.4,운동·걷기 후,약간 숨참,예,\"계단 \"\"조금\"\", 올라옴\"");
    }

    @Test
    void aMemoThatLooksLikeAFormulaIsNotRunBySheetApps() {
        String session = loginAsAdmin();
        var body = ManualReadingTest.reading("2026-01-15T08:30:00+09:00", 95, 72, null);
        body.put("memo", "=1+1");
        create(session, body);

        assertThat(exportOf(session)).endsWith(",\"'=1+1\"\r\n");
    }

    @Test
    void onlyYourOwnReadingsAreExported() {
        String admin = loginAsAdmin();
        create(admin, ManualReadingTest.reading("2026-01-15T08:30:00+09:00", 95, 72, null));

        accounts.insert("synthetic-other", passwordEncoder.encode("synthetic-other-password"), Role.USER, clock.instant());
        String other = login("synthetic-other", "synthetic-other-password");
        assertThat(exportOf(other)).isEqualTo("﻿" + ReadingCsv.HEADER + "\r\n");
    }

    @Test
    void exportNeedsLogin() {
        http.get().uri("/api/readings/export").exchange().expectStatus().isUnauthorized();
    }

    @Autowired
    AccountRepository accounts;

    @Autowired
    PasswordEncoder passwordEncoder;

    private void create(String session, Object body) {
        http.post().uri("/api/readings")
                .cookie(SESSION_COOKIE, session)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange()
                .expectStatus().isCreated();
    }

    private String exportOf(String session) {
        byte[] body = http.get().uri("/api/readings/export")
                .cookie(SESSION_COOKIE, session)
                .exchange()
                .expectStatus().isOk()
                .expectBody().returnResult().getResponseBody();
        return new String(body, StandardCharsets.UTF_8);
    }
}
