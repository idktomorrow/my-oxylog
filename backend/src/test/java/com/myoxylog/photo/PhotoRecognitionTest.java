package com.myoxylog.photo;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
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
import com.myoxylog.recognition.RecognitionUsage;
import com.myoxylog.recognition.Recognitions;
import com.myoxylog.support.FakeRecognizer;
import com.myoxylog.support.IntegrationTest;
import com.myoxylog.support.SyntheticPhotos;

/**
 * Photo → recognition → confirm → reading. The AI is a fake; photos are generated. All synthetic.
 */
class PhotoRecognitionTest extends IntegrationTest {

    // DEFAULT_NOW is 2026-01-15T00:00Z = 2026-01-15 09:00 in Korea.

    @Test
    void recognizedVitalsAreShownAndConfirmedValuesAreSavedBesideThem() {
        String session = loginAsAdmin();

        var uploaded = uploadOk(session, SyntheticPhotos.jpeg(1200, 900));

        assertThat(uploaded.status()).isEqualTo("RECOGNIZED");
        assertThat(uploaded.spo2()).isEqualTo(95);
        assertThat(uploaded.pulse()).isEqualTo(72);
        assertThat(uploaded.pi()).isEqualByComparingTo("3.4");

        var body = reading("2026-01-15T08:55:00+09:00", 96, 72, 3.4);
        body.put("photoId", uploaded.photoId());
        confirm(session, body).expectStatus().isCreated();

        today(session)
                .expectBody()
                .jsonPath("$.length()").isEqualTo(1)
                .jsonPath("$[0].spo2").isEqualTo(96)
                .jsonPath("$[0].recognizedSpo2").isEqualTo(95)
                .jsonPath("$[0].recognizedPulse").isEqualTo(72)
                .jsonPath("$[0].recognizedPi").isEqualTo(3.4)
                .jsonPath("$[0].photoId").isEqualTo((int) uploaded.photoId());
    }

    @Test
    void nothingIsSavedUntilTheUserConfirms() {
        String session = loginAsAdmin();

        uploadOk(session, SyntheticPhotos.jpeg(1200, 900));

        today(session).expectBody().jsonPath("$.length()").isEqualTo(0);
    }

    @Test
    void aValueTheAiCouldNotReadComesBackEmptyAndCanStayEmpty() {
        String session = loginAsAdmin();
        recognizer.reads(94, 80, null);

        var uploaded = uploadOk(session, SyntheticPhotos.jpeg(1200, 900));
        assertThat(uploaded.status()).isEqualTo("RECOGNIZED");
        assertThat(uploaded.pi()).isNull();

        var body = reading("2026-01-15T08:55:00+09:00", 94, 80, null);
        body.put("photoId", uploaded.photoId());
        confirm(session, body).expectStatus().isCreated();

        today(session)
                .expectBody()
                .jsonPath("$[0].pi").isEmpty()
                .jsonPath("$[0].recognizedSpo2").isEqualTo(94)
                .jsonPath("$[0].recognizedPi").isEmpty();
    }

    @Test
    void whenNothingCanBeReadTheUserIsToldPlainlyAndEntersTheValuesWithThePhotoAttached() {
        String session = loginAsAdmin();
        recognizer.readsNothing();

        var uploaded = uploadOk(session, SyntheticPhotos.jpeg(1200, 900));
        assertThat(uploaded.status()).isEqualTo("FAILED");
        assertThat(uploaded.message()).isEqualTo("사진에서 숫자를 읽지 못했어요. 숫자를 직접 넣어 주세요.");
        assertThat(uploaded.spo2()).isNull();

        var body = reading("2026-01-15T08:55:00+09:00", 97, 66, null);
        body.put("photoId", uploaded.photoId());
        confirm(session, body).expectStatus().isCreated();

        today(session)
                .expectBody()
                .jsonPath("$[0].spo2").isEqualTo(97)
                .jsonPath("$[0].photoId").isEqualTo((int) uploaded.photoId())
                .jsonPath("$[0].recognizedSpo2").isEmpty()
                .jsonPath("$[0].recognizedPulse").isEmpty();
    }

    @Test
    void whenTheAiCannotBeReachedTheUserIsToldPlainlyAndCanStillSave() {
        String session = loginAsAdmin();
        recognizer.isDown();

        var uploaded = uploadOk(session, SyntheticPhotos.jpeg(1200, 900));
        assertThat(uploaded.status()).isEqualTo("FAILED");
        assertThat(uploaded.message()).isEqualTo("지금은 사진을 읽을 수 없어요. 숫자를 직접 넣어 주세요.");

        var body = reading("2026-01-15T08:55:00+09:00", 97, 66, null);
        body.put("photoId", uploaded.photoId());
        confirm(session, body).expectStatus().isCreated();
    }

    @Test
    void valuesNoOximeterCouldShowAreDroppedFromWhatTheAiRead() {
        String session = loginAsAdmin();
        recognizer.reads(150, 0, new BigDecimal("3.4"));

        var uploaded = uploadOk(session, SyntheticPhotos.jpeg(1200, 900));

        assertThat(uploaded.status()).isEqualTo("RECOGNIZED");
        assertThat(uploaded.spo2()).isNull();
        assertThat(uploaded.pulse()).isNull();
        assertThat(uploaded.pi()).isEqualByComparingTo("3.4");
    }

    @Test
    void editingAReadingLeavesTheRecognizedVitalsAsTheyWere() {
        String session = loginAsAdmin();
        var uploaded = uploadOk(session, SyntheticPhotos.jpeg(1200, 900));
        var body = reading("2026-01-15T08:55:00+09:00", 95, 72, 3.4);
        body.put("photoId", uploaded.photoId());
        long id = confirm(session, body).expectStatus().isCreated()
                .expectBody(IdOnly.class).returnResult().getResponseBody().id();

        http.put().uri("/api/readings/" + id)
                .cookie(SESSION_COOKIE, session)
                .contentType(MediaType.APPLICATION_JSON)
                .body(reading("2026-01-15T08:50:00+09:00", 91, 99, 1.0))
                .exchange()
                .expectStatus().isOk();

        today(session)
                .expectBody()
                .jsonPath("$[0].spo2").isEqualTo(91)
                .jsonPath("$[0].recognizedSpo2").isEqualTo(95)
                .jsonPath("$[0].recognizedPulse").isEqualTo(72)
                .jsonPath("$[0].recognizedPi").isEqualTo(3.4)
                .jsonPath("$[0].photoId").isEqualTo((int) uploaded.photoId());
    }

    @Test
    void storedPhotoHasNoExifAndIsTurnedTheWayThePhoneWasHeld() {
        String session = loginAsAdmin();
        // Landscape pixels with orientation 6: the phone was held upright, so the photo is portrait.
        byte[] original = SyntheticPhotos.withExif(SyntheticPhotos.jpeg(800, 400), 6);
        assertThat(SyntheticPhotos.containsExif(original)).isTrue();

        var uploaded = uploadOk(session, original);

        for (String size : new String[] {"image", "thumbnail"}) {
            byte[] stored = photoBytes(session, uploaded.photoId(), size).expectStatus().isOk()
                    .expectBody(byte[].class).returnResult().getResponseBody();
            assertThat(SyntheticPhotos.containsExif(stored)).as(size).isFalse();
            var image = SyntheticPhotos.decode(stored);
            assertThat(image.getHeight()).as(size).isGreaterThan(image.getWidth());
            // The red/blue strip along the top edge ends up along the right edge, red at the top.
            int x = image.getWidth() - 2;
            assertThat(red(image.getRGB(x, 3))).as(size).isGreaterThan(150);
            assertThat(blue(image.getRGB(x, image.getHeight() - 4))).as(size).isGreaterThan(150);
        }
    }

    @Test
    void aFiftyMegapixelPhotoFromAModernPhoneIsStoredTurnedTheRightWay() {
        // The test JVM has a small heap (build.gradle.kts), like the server: decoding every pixel
        // of a 48 MP photo at full size does not fit.
        String session = loginAsAdmin();
        byte[] original = SyntheticPhotos.withExif(SyntheticPhotos.bigJpeg(8000, 6000), 6);

        var uploaded = uploadOk(session, original);

        byte[] stored = photoBytes(session, uploaded.photoId(), "image").expectStatus().isOk()
                .expectBody(byte[].class).returnResult().getResponseBody();
        assertThat(SyntheticPhotos.containsExif(stored)).isFalse();
        var image = SyntheticPhotos.decode(stored);
        assertThat(image.getHeight()).isGreaterThan(image.getWidth());
        assertThat(image.getHeight()).isLessThanOrEqualTo(1600).isGreaterThanOrEqualTo(800);
        int x = image.getWidth() - 2;
        assertThat(red(image.getRGB(x, 3))).isGreaterThan(150);
        assertThat(blue(image.getRGB(x, image.getHeight() - 4))).isGreaterThan(150);
    }

    @Test
    void whenThePhotoWasTakenComesBackSoAnOlderGalleryPhotoKeepsItsTime() {
        String session = loginAsAdmin();
        // Taken last night at 21:30 Korea time; the phone wrote no time offset.
        byte[] photo = SyntheticPhotos.withExif(SyntheticPhotos.jpeg(800, 600), 1, "2026:01:14 21:30:00", null);

        var uploaded = uploadOk(session, photo);

        assertThat(uploaded.capturedAt()).isEqualTo(Instant.parse("2026-01-14T12:30:00Z"));
        byte[] stored = photoBytes(session, uploaded.photoId(), "image")
                .expectBody(byte[].class).returnResult().getResponseBody();
        assertThat(SyntheticPhotos.containsExif(stored)).isFalse();
    }

    @Test
    void theTimeOffsetThePhoneWroteIsUsed() {
        String session = loginAsAdmin();
        byte[] photo = SyntheticPhotos.withExif(SyntheticPhotos.jpeg(800, 600), 1, "2026:01:14 08:00:00", "+01:00");

        assertThat(uploadOk(session, photo).capturedAt()).isEqualTo(Instant.parse("2026-01-14T07:00:00Z"));
    }

    @Test
    void aPhotoWithoutATimeOrWithATimeInTheFutureGivesNoTime() {
        String session = loginAsAdmin();

        assertThat(uploadOk(session, SyntheticPhotos.jpeg(800, 600)).capturedAt()).isNull();
        // Now is 2026-01-15 09:00 in Korea; a wrong phone clock says 10:00.
        byte[] future = SyntheticPhotos.withExif(SyntheticPhotos.jpeg(800, 600), 1, "2026:01:15 10:00:00", null);
        assertThat(uploadOk(session, future).capturedAt()).isNull();
    }

    @Test
    void storedPhotosAreCompressedToAVerificationImageAndAThumbnail() {
        String session = loginAsAdmin();

        var uploaded = uploadOk(session, SyntheticPhotos.jpeg(4000, 3000));

        byte[] image = photoBytes(session, uploaded.photoId(), "image")
                .expectBody(byte[].class).returnResult().getResponseBody();
        byte[] thumbnail = photoBytes(session, uploaded.photoId(), "thumbnail")
                .expectBody(byte[].class).returnResult().getResponseBody();
        assertThat(image.length).isLessThanOrEqualTo(200 * 1024);
        assertThat(Math.max(SyntheticPhotos.decode(image).getWidth(), SyntheticPhotos.decode(image).getHeight()))
                .isLessThanOrEqualTo(1600).isGreaterThanOrEqualTo(800);
        assertThat(SyntheticPhotos.decode(thumbnail).getWidth()).isLessThanOrEqualTo(320);
        assertThat(thumbnail.length).isLessThan(image.length);
    }

    @Test
    void photosAreOnlyShownToTheirOwnerAndOnlyTheOwnerCanAttachThem() {
        String owner = createUserAndLogIn("synthetic-owner");
        String other = createUserAndLogIn("synthetic-other");
        var uploaded = uploadOk(owner, SyntheticPhotos.jpeg(1200, 900));

        photoBytes(other, uploaded.photoId(), "image").expectStatus().isNotFound();
        photoBytes(other, uploaded.photoId(), "thumbnail").expectStatus().isNotFound();
        photoBytes(owner, uploaded.photoId() + 1000, "image").expectStatus().isNotFound();

        var body = reading("2026-01-15T08:55:00+09:00", 95, 72, null);
        body.put("photoId", uploaded.photoId());
        confirm(other, body)
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.message").isEqualTo(PHOTO_GONE);
        today(other).expectBody().jsonPath("$.length()").isEqualTo(0);
    }

    @Test
    void aPhotoBelongsToOneReadingOnly() {
        String session = loginAsAdmin();
        var uploaded = uploadOk(session, SyntheticPhotos.jpeg(1200, 900));
        var body = reading("2026-01-15T08:55:00+09:00", 95, 72, null);
        body.put("photoId", uploaded.photoId());
        confirm(session, body).expectStatus().isCreated();

        confirm(session, body)
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.message").isEqualTo(PHOTO_GONE);
        today(session).expectBody().jsonPath("$.length()").isEqualTo(1);
    }

    @Test
    void aFileThatIsNotAPhotoIsRefusedPlainly() {
        String session = loginAsAdmin();

        upload(session, "this is not a picture".getBytes(StandardCharsets.UTF_8))
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.message").isEqualTo("이 파일은 사진으로 열 수 없어요. 다른 사진으로 해 주세요.");
    }

    @Test
    void photosNeedLogin() {
        http.post().uri("/api/photos")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(photoParts(SyntheticPhotos.jpeg(100, 100)))
                .exchange()
                .expectStatus().isUnauthorized();
        http.get().uri("/api/photos/1/image").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void photosNotSavedAsAReadingAreRemovedAfterADay() throws IOException {
        String session = loginAsAdmin();
        var kept = uploadOk(session, SyntheticPhotos.jpeg(1200, 900));
        var body = reading("2026-01-15T08:55:00+09:00", 95, 72, null);
        body.put("photoId", kept.photoId());
        confirm(session, body).expectStatus().isCreated();
        var abandoned = uploadOk(session, SyntheticPhotos.jpeg(1200, 900));
        long filesBefore = photoFileCount();

        clock.advance(Duration.ofHours(23));
        cleanup.removeUnconfirmed();
        photoBytes(session, abandoned.photoId(), "image").expectStatus().isOk();

        clock.advance(Duration.ofHours(2));
        cleanup.removeUnconfirmed();
        photoBytes(session, abandoned.photoId(), "image").expectStatus().isNotFound();
        photoBytes(session, kept.photoId(), "image").expectStatus().isOk();
        assertThat(photoFileCount()).isEqualTo(filesBefore - 2);

        var late = reading("2026-01-16T09:00:00+09:00", 95, 72, null);
        late.put("photoId", abandoned.photoId());
        confirm(session, late)
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.message").isEqualTo(PHOTO_GONE);
    }

    @Test
    void tokenUsageOfEveryRecognitionIsKept() {
        String session = loginAsAdmin();
        uploadOk(session, SyntheticPhotos.jpeg(1200, 900));
        recognizer.readsNothing();
        uploadOk(session, SyntheticPhotos.jpeg(1200, 900));
        recognizer.isDown();
        uploadOk(session, SyntheticPhotos.jpeg(1200, 900));

        var usage = recognitions.usageSince(clock.instant().minus(Duration.ofDays(1)));

        assertThat(usage).containsExactly(new RecognitionUsage(FakeRecognizer.MODEL, 2, 3000, 80));
    }

    // ---- helpers ----

    static final String PHOTO_GONE = "사진을 찾을 수 없어요. 사진을 다시 올려 주세요.";

    record IdOnly(long id) {}

    @Autowired
    PhotoCleanup cleanup;

    @Autowired
    Recognitions recognitions;

    @Autowired
    PhotoProperties photoProperties;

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

    long photoFileCount() throws IOException {
        Path dir = photoProperties.dir();
        if (!Files.exists(dir)) {
            return 0;
        }
        try (var files = Files.walk(dir)) {
            return files.filter(Files::isRegularFile).count();
        }
    }

    RestTestClient.ResponseSpec photoBytes(String session, long photoId, String size) {
        return http.get().uri("/api/photos/" + photoId + "/" + size)
                .cookie(SESSION_COOKIE, session)
                .exchange();
    }

    static int red(int rgb) {
        return (rgb >> 16) & 0xFF;
    }

    static int blue(int rgb) {
        return rgb & 0xFF;
    }

    record Uploaded(long photoId, String status, Integer spo2, Integer pulse, BigDecimal pi, String message,
                    Instant capturedAt) {}

    Uploaded uploadOk(String session, byte[] jpeg) {
        return upload(session, jpeg)
                .expectStatus().isCreated()
                .expectBody(Uploaded.class)
                .returnResult().getResponseBody();
    }

    RestTestClient.ResponseSpec upload(String session, byte[] jpeg) {
        return http.post().uri("/api/photos")
                .cookie(SESSION_COOKIE, session)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(photoParts(jpeg))
                .exchange();
    }

    static LinkedMultiValueMap<String, Object> photoParts(byte[] bytes) {
        var parts = new LinkedMultiValueMap<String, Object>();
        parts.add("photo", new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return "synthetic.jpg";
            }
        });
        return parts;
    }

    static Map<String, Object> reading(String measuredAt, Integer spo2, Integer pulse, Double pi) {
        var body = new LinkedHashMap<String, Object>();
        body.put("measuredAt", measuredAt);
        body.put("spo2", spo2);
        body.put("pulse", pulse);
        body.put("pi", pi);
        return body;
    }

    RestTestClient.ResponseSpec confirm(String session, Map<String, Object> body) {
        return http.post().uri("/api/readings")
                .cookie(SESSION_COOKIE, session)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange();
    }

    RestTestClient.ResponseSpec today(String session) {
        return http.get().uri("/api/readings")
                .cookie(SESSION_COOKIE, session)
                .exchange();
    }
}
