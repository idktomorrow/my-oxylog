package com.myoxylog.photo;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.myoxylog.account.AccountRepository;
import com.myoxylog.account.Role;
import com.myoxylog.auth.CurrentUser;
import com.myoxylog.recognition.RecognizedVitals;

@RestController
class PhotoController {

    private final PhotoUploads uploads;
    private final PhotoRepository photos;
    private final PhotoStorage storage;
    private final AccountRepository accounts;
    private final UploadAllowance allowance;

    PhotoController(PhotoUploads uploads, PhotoRepository photos, PhotoStorage storage, AccountRepository accounts,
                    UploadAllowance allowance) {
        this.uploads = uploads;
        this.photos = photos;
        this.storage = storage;
        this.accounts = accounts;
        this.allowance = allowance;
    }

    /**
     * status RECOGNIZED: at least one value was read (unread ones are null) — show the confirm screen.
     * status FAILED: nothing could be read — {@code message} says so plainly; go to manual entry with
     * the photo still attached ({@code photoId}).
     * status LIMIT_REACHED: a recognition limit was reached, so the AI was not asked — same as FAILED
     * for the screen: show {@code message}, then manual entry with the photo attached.
     * {@code capturedAt}: when the photo was taken (from the photo itself), to prefill the reading's
     * time; null when unknown.
     * 429 {message}: this user may not store more photos now (the demo account's limits).
     */
    record UploadResponse(long photoId, String status, Integer spo2, Integer pulse, BigDecimal pi, String message,
                          Instant capturedAt) {}

    @PostMapping("/api/photos")
    @ResponseStatus(HttpStatus.CREATED)
    UploadResponse upload(@AuthenticationPrincipal CurrentUser user, @RequestParam("photo") MultipartFile photo) {
        allowance.refusal(user).ifPresent(message -> {
            throw new UploadRefusedException(message);
        });
        byte[] bytes;
        try {
            bytes = photo.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        var uploaded = uploads.upload(user.accountId(), bytes);
        RecognizedVitals v = uploaded.recognized();
        return switch (v.outcome()) {
            case RECOGNIZED -> new UploadResponse(uploaded.photoId(), "RECOGNIZED", v.spo2(), v.pulse(), v.pi(), null,
                    uploaded.capturedAt());
            case UNREADABLE -> failed(uploaded, "사진에서 숫자를 읽지 못했어요. 숫자를 직접 넣어 주세요.");
            case UNAVAILABLE -> failed(uploaded, "지금은 사진을 읽을 수 없어요. 숫자를 직접 넣어 주세요.");
            case LIMIT_REACHED_TODAY -> limitReached(uploaded,
                    "오늘은 사진으로 읽을 수 있는 횟수를 다 썼어요. 오늘은 숫자를 직접 넣어 주세요.");
            case LIMIT_REACHED_THIS_MONTH -> limitReached(uploaded,
                    "이번 달은 사진으로 더 읽을 수 없어요. 숫자를 직접 넣어 주세요.");
        };
    }

    private static UploadResponse limitReached(PhotoUploads.Uploaded uploaded, String message) {
        return new UploadResponse(uploaded.photoId(), "LIMIT_REACHED", null, null, null, message, uploaded.capturedAt());
    }

    private static UploadResponse failed(PhotoUploads.Uploaded uploaded, String message) {
        return new UploadResponse(uploaded.photoId(), "FAILED", null, null, null, message, uploaded.capturedAt());
    }

    /** Compressed verification image. See {@link #viewable} for who may see it; anyone else gets 404. */
    @GetMapping("/api/photos/{id}/image")
    ResponseEntity<byte[]> image(@AuthenticationPrincipal CurrentUser user, @PathVariable long id) {
        return viewable(user, id)
                .map(p -> jpeg(storage.read(p.imagePath())))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** Thumbnail. See {@link #viewable} for who may see it; anyone else gets 404. */
    @GetMapping("/api/photos/{id}/thumbnail")
    ResponseEntity<byte[]> thumbnail(@AuthenticationPrincipal CurrentUser user, @PathVariable long id) {
        return viewable(user, id)
                .map(p -> jpeg(storage.read(p.thumbnailPath())))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * Deletes only the photo of one of the user's own readings (files included). The reading and the
     * values the AI read stay. Someone else's reading, or one without a photo, gets 404. Admins have no
     * way to do this for the accounts they manage: their access to photos is read-only.
     */
    @DeleteMapping("/api/readings/{readingId}/photo")
    ResponseEntity<Void> deleteOfReading(@AuthenticationPrincipal CurrentUser user, @PathVariable long readingId) {
        return photos.deleteOfOwnReading(user.accountId(), readingId)
                .map(p -> {
                    storage.delete(p.imagePath());
                    storage.delete(p.thumbnailPath());
                    return ResponseEntity.noContent().<Void>build();
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** The photo if the user owns it, or is the admin who made the owner's account (read-only). */
    private Optional<Photo> viewable(CurrentUser user, long id) {
        return photos.findById(id).filter(p -> p.accountId() == user.accountId()
                || (user.role() == Role.ADMIN && accounts.findManaged(user.accountId(), p.accountId()).isPresent()));
    }

    private static ResponseEntity<byte[]> jpeg(byte[] bytes) {
        // A photo's bytes never change for its id. Private: only this browser may keep a copy.
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate())
                .body(bytes);
    }
}
