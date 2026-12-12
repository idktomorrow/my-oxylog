package com.myoxylog.photo;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.util.LinkedMultiValueMap;

import com.myoxylog.account.AccountRepository;
import com.myoxylog.account.Role;
import com.myoxylog.support.IntegrationTest;
import com.myoxylog.support.SyntheticPhotos;

/**
 * Reading detail (측정 기록 상세), deleting only the photo, and who may see a photo. All synthetic.
 */
class ReadingDetailAndPhotoTest extends IntegrationTest {

    // DEFAULT_NOW is 2026-01-15T00:00Z = 2026-01-15 09:00 in Korea.

    @Test
    void theDetailOfAReadingHasEveryItemAndItsPhoto() {
        String mom = createUserAndLogIn("synthetic-mom");
        long photoId = uploadPhoto(mom);
        var body = reading(photoId);
        body.put("pi", 2.5);
        body.put("activity", "AFTER_EXERCISE");
        body.put("breathlessness", "SLIGHT");
        body.put("oxygenInUse", true);
        long id = save(mom, body);

        detail(mom, id)
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.id").isEqualTo((int) id)
                .jsonPath("$.measuredAt").isEqualTo("2026-01-14T23:30:00Z")
                .jsonPath("$.spo2").isEqualTo(96)
                .jsonPath("$.pulse").isEqualTo(71)
                .jsonPath("$.pi").isEqualTo(2.5)
                .jsonPath("$.activity").isEqualTo("AFTER_EXERCISE")
                .jsonPath("$.breathlessness").isEqualTo("SLIGHT")
                .jsonPath("$.oxygenInUse").isEqualTo(true)
                .jsonPath("$.photoId").isEqualTo((int) photoId)
                .jsonPath("$.recognizedSpo2").isEqualTo(95);
        photo(mom, photoId, "image").expectStatus().isOk();
    }

    @Test
    void someoneElsesReadingLooksMissing() {
        String mom = createUserAndLogIn("synthetic-mom");
        String other = createUserAndLogIn("synthetic-other");
        long id = save(mom, reading(null));

        detail(other, id).expectStatus().isNotFound();
        detail(mom, id + 1000).expectStatus().isNotFound();
    }

    @Test
    void deletingThePhotoKeepsTheReadingAndWhatTheAiReadButRemovesTheFiles() throws IOException {
        String mom = createUserAndLogIn("synthetic-mom");
        long photoId = uploadPhoto(mom);
        long id = save(mom, reading(photoId));
        long filesBefore = photoFileCount();

        deletePhoto(mom, id).expectStatus().isNoContent();

        detail(mom, id)
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.spo2").isEqualTo(96)
                .jsonPath("$.pulse").isEqualTo(71)
                .jsonPath("$.photoId").isEmpty()
                .jsonPath("$.recognizedSpo2").isEqualTo(95)
                .jsonPath("$.recognizedPulse").isEqualTo(72)
                .jsonPath("$.recognizedPi").isEqualTo(3.4);
        photo(mom, photoId, "image").expectStatus().isNotFound();
        photo(mom, photoId, "thumbnail").expectStatus().isNotFound();
        assertThat(photoFileCount()).isEqualTo(filesBefore - 2);
        calendar(mom).expectBody()
                .jsonPath("$.days[0].readingCount").isEqualTo(1)
                .jsonPath("$.days[0].thumbnailPhotoId").isEmpty();
    }

    @Test
    void aReadingWithoutAPhotoHasNoPhotoToDelete() {
        String mom = createUserAndLogIn("synthetic-mom");
        long id = save(mom, reading(null));

        deletePhoto(mom, id).expectStatus().isNotFound();
        detail(mom, id).expectStatus().isOk();
    }

    @Test
    void onlyTheOwnerCanDeleteAPhoto() {
        String admin = loginAsAdmin();
        long momId = createManagedAccount(admin, "synthetic-mom");
        String mom = login("synthetic-mom", "synthetic-mom-password");
        String other = createUserAndLogIn("synthetic-other");
        long photoId = uploadPhoto(mom);
        long id = save(mom, reading(photoId));

        deletePhoto(other, id).expectStatus().isNotFound();
        deletePhoto(admin, id).expectStatus().isNotFound();

        photo(mom, photoId, "image").expectStatus().isOk();
        managedReadings(admin, momId).expectBody().jsonPath("$[0].photoId").isEqualTo((int) photoId);
    }

    @Test
    void theAdminWhoMadeTheAccountCanSeeItsPhotosButNobodyElse() {
        String admin = loginAsAdmin();
        createManagedAccount(admin, "synthetic-mom");
        String mom = login("synthetic-mom", "synthetic-mom-password");
        long photoId = uploadPhoto(mom);
        save(mom, reading(photoId));
        String otherAdmin = secondAdmin();
        String otherUser = createUserAndLogIn("synthetic-other");

        photo(admin, photoId, "image").expectStatus().isOk().expectHeader().contentType(MediaType.IMAGE_JPEG);
        photo(admin, photoId, "thumbnail").expectStatus().isOk();
        photo(otherAdmin, photoId, "image").expectStatus().isNotFound();
        photo(otherAdmin, photoId, "thumbnail").expectStatus().isNotFound();
        photo(otherUser, photoId, "image").expectStatus().isNotFound();
        http.get().uri("/api/photos/{id}/image", photoId).exchange().expectStatus().isUnauthorized();
    }

    @Test
    void anAdminCannotSeeTheirManagedAccountsReadingThroughTheOwnersAddress() {
        String admin = loginAsAdmin();
        createManagedAccount(admin, "synthetic-mom");
        long id = save(login("synthetic-mom", "synthetic-mom-password"), reading(null));

        // The owner's endpoints stay owner-only; the admin reads through /api/admin/**.
        detail(admin, id).expectStatus().isNotFound();
    }

    @Test
    void theAdminSeesTheCalendarOfAnAccountTheyMadeOnly() {
        String admin = loginAsAdmin();
        long momId = createManagedAccount(admin, "synthetic-mom");
        String mom = login("synthetic-mom", "synthetic-mom-password");
        long photoId = uploadPhoto(mom);
        save(mom, reading(photoId));

        managedCalendar(admin, momId)
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.days.length()").isEqualTo(1)
                .jsonPath("$.days[0].date").isEqualTo("2026-01-15")
                .jsonPath("$.days[0].thumbnailPhotoId").isEqualTo((int) photoId);
        managedCalendar(secondAdmin(), momId).expectStatus().isNotFound();
        managedCalendar(mom, momId).expectStatus().isForbidden();
    }

    // ---- helpers ----

    @Autowired
    AccountRepository accounts;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    PhotoProperties photoProperties;

    String createUserAndLogIn(String username) {
        String password = username + "-password";
        accounts.insert(username, passwordEncoder.encode(password), Role.USER, clock.instant());
        return login(username, password);
    }

    /** A synthetic second admin (there is no API for creating admins). Returns its session. */
    String secondAdmin() {
        accounts.insert("synthetic-admin-2", passwordEncoder.encode("admin-2-password"), Role.ADMIN, clock.instant());
        return login("synthetic-admin-2", "admin-2-password");
    }

    record CreatedAccount(long id) {}

    long createManagedAccount(String adminSession, String username) {
        return http.post().uri("/api/admin/accounts")
                .cookie(SESSION_COOKIE, adminSession)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("username", username, "password", username + "-password"))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(CreatedAccount.class).returnResult().getResponseBody().id();
    }

    long photoFileCount() throws IOException {
        Path dir = photoProperties.dir();
        if (!Files.exists(dir)) {
            return 0;
        }
        try (var files = Files.walk(dir)) {
            return files.filter(Files::isRegularFile).count();
        }
    }

    record Uploaded(long photoId) {}

    /** The fake AI reads 95 / 72 / 3.4. */
    long uploadPhoto(String session) {
        var parts = new LinkedMultiValueMap<String, Object>();
        parts.add("photo", new ByteArrayResource(SyntheticPhotos.jpeg(600, 400)) {
            @Override
            public String getFilename() {
                return "synthetic.jpg";
            }
        });
        return http.post().uri("/api/photos")
                .cookie(SESSION_COOKIE, session)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(parts)
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Uploaded.class).returnResult().getResponseBody().photoId();
    }

    static Map<String, Object> reading(Long photoId) {
        var body = new LinkedHashMap<String, Object>();
        body.put("measuredAt", "2026-01-15T08:30:00+09:00");
        body.put("spo2", 96);
        body.put("pulse", 71);
        body.put("photoId", photoId);
        return body;
    }

    record IdOnly(long id) {}

    long save(String session, Map<String, Object> body) {
        return http.post().uri("/api/readings")
                .cookie(SESSION_COOKIE, session)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange()
                .expectStatus().isCreated()
                .expectBody(IdOnly.class).returnResult().getResponseBody().id();
    }

    RestTestClient.ResponseSpec detail(String session, long id) {
        return http.get().uri("/api/readings/{id}", id).cookie(SESSION_COOKIE, session).exchange();
    }

    RestTestClient.ResponseSpec deletePhoto(String session, long readingId) {
        return http.delete().uri("/api/readings/{id}/photo", readingId).cookie(SESSION_COOKIE, session).exchange();
    }

    RestTestClient.ResponseSpec photo(String session, long photoId, String size) {
        return http.get().uri("/api/photos/{id}/{size}", photoId, size).cookie(SESSION_COOKIE, session).exchange();
    }

    RestTestClient.ResponseSpec calendar(String session) {
        return http.get().uri("/api/calendar?month=2026-01").cookie(SESSION_COOKIE, session).exchange();
    }

    RestTestClient.ResponseSpec managedCalendar(String session, long accountId) {
        return http.get().uri("/api/admin/accounts/{id}/calendar?month=2026-01", accountId)
                .cookie(SESSION_COOKIE, session).exchange();
    }

    RestTestClient.ResponseSpec managedReadings(String session, long accountId) {
        return http.get().uri("/api/admin/accounts/{id}/readings?date=2026-01-15", accountId)
                .cookie(SESSION_COOKIE, session).exchange();
    }
}
