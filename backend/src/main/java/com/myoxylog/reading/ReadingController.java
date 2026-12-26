package com.myoxylog.reading;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.myoxylog.auth.CurrentUser;
import com.myoxylog.photo.PhotoAttachments;
import com.myoxylog.config.ClockConfig;

@RestController
class ReadingController {

    private static final String PHOTO_GONE = "사진을 찾을 수 없어요. 사진을 다시 올려 주세요.";

    private final ReadingRepository readings;
    private final PhotoAttachments photos;
    private final Clock clock;

    ReadingController(ReadingRepository readings, PhotoAttachments photos, Clock clock) {
        this.readings = readings;
        this.photos = photos;
        this.clock = clock;
    }

    /** {@code photoId} (create only) attaches an uploaded photo and the vitals the AI read from it. */
    record NewReading(OffsetDateTime measuredAt, Integer spo2, Integer pulse, BigDecimal pi,
                      Activity activity, Breathlessness breathlessness, Boolean oxygenInUse, Long photoId,
                      String memo) {}

    @PostMapping("/api/readings")
    @ResponseStatus(HttpStatus.CREATED)
    Reading create(@AuthenticationPrincipal CurrentUser user, @RequestBody NewReading body) {
        var input = ReadingRules.check(body.measuredAt(), body.spo2(), body.pulse(), body.pi(),
                body.activity(), body.breathlessness(), body.oxygenInUse(), body.memo(), clock.instant());
        if (body.photoId() == null) {
            return readings.insert(user.accountId(), input, null, clock.instant());
        }
        var photo = photos.forNewReading(user.accountId(), body.photoId())
                .orElseThrow(() -> new InvalidReadingException(PHOTO_GONE));
        try {
            return readings.insert(user.accountId(), input, photo, clock.instant());
        } catch (DataIntegrityViolationException e) {
            // Another save took the photo first, or it was cleaned up a moment ago.
            throw new InvalidReadingException(PHOTO_GONE);
        }
    }

    /** One of the user's own readings, with every item (측정 기록 상세). Someone else's looks missing. */
    @GetMapping("/api/readings/{id}")
    Reading detail(@AuthenticationPrincipal CurrentUser user, @PathVariable long id) {
        return readings.findOwned(user.accountId(), id).orElseThrow(ReadingNotFoundException::new);
    }

    /** Fixes every item of one of the user's own readings. Someone else's reading looks missing. */
    @PutMapping("/api/readings/{id}")
    Reading update(@AuthenticationPrincipal CurrentUser user, @PathVariable long id, @RequestBody NewReading body) {
        var input = ReadingRules.check(body.measuredAt(), body.spo2(), body.pulse(), body.pi(),
                body.activity(), body.breathlessness(), body.oxygenInUse(), body.memo(), clock.instant());
        return readings.update(user.accountId(), id, input, clock.instant())
                .orElseThrow(ReadingNotFoundException::new);
    }

    /** Deletes one of the user's own readings. Someone else's reading looks missing. */
    @DeleteMapping("/api/readings/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal CurrentUser user, @PathVariable long id) {
        if (!readings.delete(user.accountId(), id)) {
            throw new ReadingNotFoundException();
        }
    }

    /** Every one of the user's own readings as a CSV file to keep (기록 내보내기). */
    @GetMapping("/api/readings/export")
    ResponseEntity<byte[]> export(@AuthenticationPrincipal CurrentUser user) {
        String csv = ReadingCsv.write(readings.findAll(user.accountId()), ClockConfig.KOREA);
        LocalDate today = LocalDate.now(clock.withZone(ClockConfig.KOREA));
        var disposition = ContentDisposition.attachment()
                .filename("산소일기-기록-" + today + ".csv", StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header("Content-Disposition", disposition.toString())
                .header("Cache-Control", "no-store")
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    /** Readings of one day in Korean time (default: today), oldest first. */
    @GetMapping("/api/readings")
    List<Reading> list(@AuthenticationPrincipal CurrentUser user, @RequestParam Optional<LocalDate> date) {
        LocalDate day = date.orElseGet(() -> LocalDate.now(clock.withZone(ClockConfig.KOREA)));
        return readings.findBetween(user.accountId(),
                day.atStartOfDay(ClockConfig.KOREA).toInstant(),
                day.plusDays(1).atStartOfDay(ClockConfig.KOREA).toInstant());
    }
}
