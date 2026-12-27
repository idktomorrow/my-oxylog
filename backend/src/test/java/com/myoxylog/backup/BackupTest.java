package com.myoxylog.backup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.util.LinkedMultiValueMap;

import com.myoxylog.account.AccountRepository;
import com.myoxylog.account.Role;
import com.myoxylog.support.FakeGoogleDrive;
import com.myoxylog.support.IntegrationTest;
import com.myoxylog.support.SyntheticPhotos;

/** 자동 백업: connecting Google Drive, daily backups, keeping the newest, and restoring. Synthetic data only. */
class BackupTest extends IntegrationTest {

    // DEFAULT_NOW is 2026-01-15T00:00Z = 2026-01-15 09:00 in Korea.

    @Autowired
    Backups backups;

    @Autowired
    BackupArchive archive;

    @Autowired
    AccountRepository accounts;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Test
    void backupStartsOffAndNotConnected() {
        status(loginAsAdmin()).expectStatus().isOk().expectBody()
                .jsonPath("$.googleReady").isEqualTo(true)
                .jsonPath("$.connectAt").isEqualTo("http://localhost:8080")
                .jsonPath("$.connected").isEqualTo(false)
                .jsonPath("$.enabled").isEqualTo(false)
                .jsonPath("$.keep").isEqualTo(14);
    }

    @Test
    void connectingGoogleDriveThroughSignIn() {
        String admin = loginAsAdmin();
        connect(admin, "code-1");

        status(admin).expectBody()
                .jsonPath("$.connected").isEqualTo(true)
                .jsonPath("$.googleEmail").isEqualTo(FakeGoogleDrive.EMAIL)
                .jsonPath("$.enabled").isEqualTo(false);
    }

    @Test
    void googlesAnswerIsTakenOnlyWithAFreshStateFromAConnectPress() {
        String admin = loginAsAdmin();
        callback("made-up", "code-1").expectHeader().location("/?backup=failed");

        String state = startConnect(admin);
        callback(state, "code-1").expectHeader().location("/?backup=connected");
        callback(state, "code-2").expectHeader().location("/?backup=failed"); // used up

        String late = startConnect(admin);
        clock.advance(Duration.ofMinutes(11));
        callback(late, "code-3").expectHeader().location("/?backup=failed");

        callback(startConnect(admin), null).expectHeader().location("/?backup=failed"); // admin said no
        status(admin).expectBody().jsonPath("$.connected").isEqualTo(true);
    }

    @Test
    void onlyTheAdminCanSeeOrChangeBackups() {
        http.get().uri("/api/admin/backup").exchange().expectStatus().isUnauthorized();
        accounts.insert("synthetic-user", passwordEncoder.encode("synthetic-user-pw"), Role.USER, clock.instant());
        String user = login("synthetic-user", "synthetic-user-pw");
        status(user).expectStatus().isForbidden();
        http.post().uri("/api/admin/backup/google").cookie(SESSION_COOKIE, user).exchange().expectStatus().isForbidden();
    }

    @Test
    void backupsCannotBeTurnedOnBeforeConnecting() {
        setEnabled(loginAsAdmin(), true)
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.message").isEqualTo(BackupController.CONNECT_FIRST);
    }

    @Test
    void turningBackupsOnMakesTheFirstBackupRightAway() {
        String admin = loginAsAdmin();
        connect(admin, "code-1");

        setEnabled(admin, true).expectStatus().isOk();
        awaitIdle();

        assertThat(drive.files()).singleElement()
                .satisfies(f -> assertThat(f.name()).isEqualTo("산소일기-백업-2026-01-15-0900.zip"));
        status(admin).expectBody()
                .jsonPath("$.enabled").isEqualTo(true)
                .jsonPath("$.lastFileName").isEqualTo("산소일기-백업-2026-01-15-0900.zip")
                .jsonPath("$.lastSuccessAt").isEqualTo("2026-01-15T00:00:00Z")
                .jsonPath("$.lastError").doesNotExist();
    }

    @Test
    void aBackupRunsOncePerDayAtThreeOrWhenOneWasMissed() {
        String admin = loginAsAdmin();
        connect(admin, "code-1");
        setEnabled(admin, true);
        awaitIdle(); // first backup at 09:00

        clock.advance(Duration.ofHours(1)); // 10:00
        backups.runIfDue();
        awaitIdle();
        assertThat(drive.files()).hasSize(1);

        clock.advance(Duration.ofHours(17)); // next day 03:00
        backups.runIfDue();
        awaitIdle();
        assertThat(drive.files()).hasSize(2);

        clock.advance(Duration.ofHours(26)); // computer was off at 03:00: the next check catches up
        backups.runIfDue();
        awaitIdle();
        assertThat(drive.files()).hasSize(3);
    }

    @Test
    void nothingRunsWhileBackupsAreOff() {
        String admin = loginAsAdmin();
        connect(admin, "code-1");
        clock.advance(Duration.ofHours(18)); // 03:00
        backups.runIfDue();
        awaitIdle();
        assertThat(drive.files()).isEmpty();
    }

    @Test
    void onlyTheNewestBackupsAreKeptAndOtherFilesAreLeftAlone() {
        String admin = loginAsAdmin();
        connect(admin, "code-1");
        runNow(admin); // makes the folder
        String folder = drive.folder();
        for (int day = 1; day <= 14; day++) {
            drive.put(folder, "산소일기-백업-2025-12-%02d-0300.zip".formatted(day));
        }
        drive.put(folder, "엄마 메모.txt");

        clock.advance(Duration.ofDays(1));
        runNow(admin);

        var names = drive.files().stream().map(FakeGoogleDrive.Stored::name).toList();
        assertThat(names).hasSize(15)
                .contains("엄마 메모.txt", "산소일기-백업-2026-01-16-0900.zip", "산소일기-백업-2026-01-15-0900.zip",
                        "산소일기-백업-2025-12-03-0300.zip")
                .doesNotContain("산소일기-백업-2025-12-01-0300.zip", "산소일기-백업-2025-12-02-0300.zip");
    }

    @Test
    void whenGoogleTakesTheConnectionBackBackupsStopAndSaySo() {
        String admin = loginAsAdmin();
        connect(admin, "code-1");
        setEnabled(admin, true);
        awaitIdle();
        drive.refuseTokens();

        runNow(admin);

        status(admin).expectBody()
                .jsonPath("$.connected").isEqualTo(false)
                .jsonPath("$.enabled").isEqualTo(false)
                .jsonPath("$.lastError").isEqualTo(Backups.REVOKED);
    }

    @Test
    void aFailedUploadIsShownAndTriedAgainLater() {
        String admin = loginAsAdmin();
        connect(admin, "code-1");
        drive.failUploads();
        setEnabled(admin, true);
        awaitIdle();

        status(admin).expectBody()
                .jsonPath("$.connected").isEqualTo(true)
                .jsonPath("$.enabled").isEqualTo(true)
                .jsonPath("$.lastError").isEqualTo(Backups.FAILED)
                .jsonPath("$.lastSuccessAt").doesNotExist();

        drive.reset();
        clock.advance(Duration.ofHours(1));
        backups.runIfDue();
        awaitIdle();
        status(admin).expectBody().jsonPath("$.lastError").doesNotExist();
    }

    @Test
    void disconnectingTurnsBackupsOffAndTellsGoogle() {
        String admin = loginAsAdmin();
        connect(admin, "code-1");
        setEnabled(admin, true);
        awaitIdle();

        http.delete().uri("/api/admin/backup/google").cookie(SESSION_COOKIE, admin).exchange().expectStatus().isOk();

        assertThat(drive.revoked()).containsExactly("refresh-code-1");
        status(admin).expectBody()
                .jsonPath("$.connected").isEqualTo(false)
                .jsonPath("$.enabled").isEqualTo(false);
    }

    @Test
    void aBackupBringsEveryReadingAndPhotoBack() throws IOException {
        String admin = loginAsAdmin();
        long photoId = uploadPhoto(admin);
        createReading(admin, reading("2026-01-15T08:00:00+09:00", 94, 81, photoId, "계단 후"));
        createReading(admin, reading("2026-01-15T08:30:00+09:00", 96, 75, null, null));
        byte[] photoBefore = photo(admin, photoId);
        connect(admin, "code-1");
        runNow(admin);
        byte[] backup = drive.files().getFirst().bytes();
        assertThat(new String(backup, StandardCharsets.ISO_8859_1)).doesNotContain("refresh-code-1");

        // Everything changes after the backup...
        long laterPhoto = uploadPhoto(admin);
        createReading(admin, reading("2026-01-15T08:50:00+09:00", 90, 99, laterPhoto, null));
        long first = today(admin).getFirst().id();
        http.delete().uri("/api/readings/{id}", first).cookie(SESSION_COOKIE, admin).exchange().expectStatus().isNoContent();

        archive.restore(new ByteArrayInputStream(backup));

        // ...and is as it was. Login sessions came back too, so the same session still works.
        var readings = today(admin);
        assertThat(readings).extracting(Row::spo2).containsExactly(94, 96);
        assertThat(readings.getFirst().memo()).isEqualTo("계단 후");
        assertThat(photo(admin, photoId)).isEqualTo(photoBefore);
        http.get().uri("/api/photos/{id}/image", laterPhoto).cookie(SESSION_COOKIE, admin).exchange()
                .expectStatus().isNotFound();
        status(admin).expectBody().jsonPath("$.connected").isEqualTo(true); // settings are not in backups

        // New readings get fresh ids after a restore.
        createReading(admin, reading("2026-01-15T09:00:00+09:00", 95, 70, null, null));
        assertThat(today(admin)).hasSize(3);
    }

    @Test
    void aBackupOfAnotherAppVersionIsRefusedAndNothingChanges() throws IOException {
        String admin = loginAsAdmin();
        createReading(admin, reading("2026-01-15T08:00:00+09:00", 94, 81, null, null));
        var out = new ByteArrayOutputStream();
        archive.write(out);
        byte[] other = withManifest(out.toByteArray(), m -> m.replace(
                "\"schemaVersion\":\"" + archive.schemaVersion() + "\"", "\"schemaVersion\":\"1\""));
        createReading(admin, reading("2026-01-15T08:30:00+09:00", 96, 75, null, null));

        assertThatThrownBy(() -> archive.restore(new ByteArrayInputStream(other)))
                .isInstanceOf(BackupArchive.IncompatibleBackupException.class);
        assertThat(today(admin)).hasSize(2);
    }

    // ---- helpers ----

    record Row(long id, int spo2, String memo) {}

    record Link(String url) {}

    record Uploaded(long photoId) {}

    private RestTestClient.ResponseSpec status(String session) {
        return http.get().uri("/api/admin/backup").cookie(SESSION_COOKIE, session).exchange();
    }

    private RestTestClient.ResponseSpec setEnabled(String session, boolean enabled) {
        return http.put().uri("/api/admin/backup").cookie(SESSION_COOKIE, session)
                .contentType(MediaType.APPLICATION_JSON).body(Map.of("enabled", enabled)).exchange();
    }

    private String startConnect(String session) {
        String url = http.post().uri("/api/admin/backup/google").cookie(SESSION_COOKIE, session).exchange()
                .expectStatus().isOk()
                .expectBody(Link.class).returnResult().getResponseBody().url();
        return url.substring(url.indexOf("state=") + "state=".length());
    }

    private RestTestClient.ResponseSpec callback(String state, String code) {
        var uri = new StringBuilder("/api/backup/google/callback?state=").append(state);
        if (code != null) uri.append("&code=").append(code);
        else uri.append("&error=access_denied");
        return http.get().uri(uri.toString()).exchange().expectStatus().isFound();
    }

    private void connect(String session, String code) {
        callback(startConnect(session), code).expectHeader().location("/?backup=connected");
    }

    private void runNow(String session) {
        http.post().uri("/api/admin/backup/run").cookie(SESSION_COOKIE, session).exchange().expectStatus().isAccepted();
        awaitIdle();
    }

    private void awaitIdle() {
        long until = System.nanoTime() + Duration.ofSeconds(20).toNanos();
        while (backups.running()) {
            if (System.nanoTime() > until) throw new AssertionError("backup did not finish");
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
        }
    }

    private long uploadPhoto(String session) {
        var parts = new LinkedMultiValueMap<String, Object>();
        parts.add("photo", new ByteArrayResource(SyntheticPhotos.jpeg(600, 400)) {
            @Override
            public String getFilename() {
                return "synthetic.jpg";
            }
        });
        return http.post().uri("/api/photos").cookie(SESSION_COOKIE, session)
                .contentType(MediaType.MULTIPART_FORM_DATA).body(parts).exchange()
                .expectStatus().isCreated()
                .expectBody(Uploaded.class).returnResult().getResponseBody().photoId();
    }

    private byte[] photo(String session, long photoId) {
        return http.get().uri("/api/photos/{id}/image", photoId).cookie(SESSION_COOKIE, session).exchange()
                .expectStatus().isOk()
                .expectBody(byte[].class).returnResult().getResponseBody();
    }

    private static Map<String, Object> reading(String at, int spo2, int pulse, Long photoId, String memo) {
        var body = new LinkedHashMap<String, Object>();
        body.put("measuredAt", at);
        body.put("spo2", spo2);
        body.put("pulse", pulse);
        body.put("photoId", photoId);
        body.put("memo", memo);
        return body;
    }

    private void createReading(String session, Map<String, Object> body) {
        http.post().uri("/api/readings").cookie(SESSION_COOKIE, session)
                .contentType(MediaType.APPLICATION_JSON).body(body).exchange()
                .expectStatus().isCreated();
    }

    private java.util.List<Row> today(String session) {
        return http.get().uri("/api/readings").cookie(SESSION_COOKIE, session).exchange()
                .expectStatus().isOk()
                .expectBody(new org.springframework.core.ParameterizedTypeReference<java.util.List<Row>>() {})
                .returnResult().getResponseBody();
    }

    private static byte[] withManifest(byte[] zip, java.util.function.UnaryOperator<String> change) throws IOException {
        var out = new ByteArrayOutputStream();
        try (var in = new ZipInputStream(new ByteArrayInputStream(zip)); var z = new ZipOutputStream(out)) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                byte[] bytes = in.readAllBytes();
                if (e.getName().equals("manifest.json")) {
                    bytes = change.apply(new String(bytes, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
                }
                z.putNextEntry(new ZipEntry(e.getName()));
                z.write(bytes);
                z.closeEntry();
            }
        }
        return out.toByteArray();
    }
}
