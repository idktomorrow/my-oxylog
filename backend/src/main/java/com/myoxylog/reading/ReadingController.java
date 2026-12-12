package com.myoxylog.reading;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.myoxylog.auth.CurrentUser;
import com.myoxylog.config.ClockConfig;

@RestController
class ReadingController {

    private final ReadingRepository readings;
    private final Clock clock;

    ReadingController(ReadingRepository readings, Clock clock) {
        this.readings = readings;
        this.clock = clock;
    }

    record NewReading(OffsetDateTime measuredAt, Integer spo2, Integer pulse, BigDecimal pi,
                      Activity activity, Breathlessness breathlessness, Boolean oxygenInUse) {}

    @PostMapping("/api/readings")
    @ResponseStatus(HttpStatus.CREATED)
    Reading create(@AuthenticationPrincipal CurrentUser user, @RequestBody NewReading body) {
        var input = ReadingRules.check(body.measuredAt(), body.spo2(), body.pulse(), body.pi(),
                body.activity(), body.breathlessness(), body.oxygenInUse(), clock.instant());
        return readings.insert(user.accountId(), input, clock.instant());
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
