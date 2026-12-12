package com.myoxylog.admin;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.myoxylog.account.AccountRepository;
import com.myoxylog.admin.AdminErrors.AdminRequestException;
import com.myoxylog.auth.CurrentUser;
import com.myoxylog.calendar.CalendarMonth;
import com.myoxylog.calendar.Calendars;
import com.myoxylog.config.ClockConfig;
import com.myoxylog.reading.Reading;
import com.myoxylog.reading.ReadingRepository;

/**
 * Read-only view of the readings of an account the admin created (ADR-0004). There is
 * deliberately no write endpoint here: only the account's owner changes their readings.
 */
@RestController
class AdminReadingController {

    private final AccountRepository accounts;
    private final ReadingRepository readings;
    private final Calendars calendars;
    private final Clock clock;

    AdminReadingController(AccountRepository accounts, ReadingRepository readings, Calendars calendars, Clock clock) {
        this.accounts = accounts;
        this.readings = readings;
        this.calendars = calendars;
        this.clock = clock;
    }

    /** The monthly calendar of a managed account (YYYY-MM; default: this month in Korea). */
    @GetMapping("/api/admin/accounts/{id}/calendar")
    CalendarMonth calendar(@AuthenticationPrincipal CurrentUser admin, @PathVariable long id,
                           @RequestParam Optional<String> month) {
        var account = accounts.findManaged(admin.accountId(), id)
                .orElseThrow(() -> new AdminRequestException(HttpStatus.NOT_FOUND, AdminAccountController.NO_SUCH_ACCOUNT));
        return calendars.month(account.id(), month.orElse(null));
    }

    /** Readings of one day in Korean time (default: today), oldest first. */
    @GetMapping("/api/admin/accounts/{id}/readings")
    List<Reading> list(@AuthenticationPrincipal CurrentUser admin, @PathVariable long id,
                       @RequestParam Optional<LocalDate> date) {
        var account = accounts.findManaged(admin.accountId(), id)
                .orElseThrow(() -> new AdminRequestException(HttpStatus.NOT_FOUND, AdminAccountController.NO_SUCH_ACCOUNT));
        LocalDate day = date.orElseGet(() -> LocalDate.now(clock.withZone(ClockConfig.KOREA)));
        return readings.findBetween(account.id(),
                day.atStartOfDay(ClockConfig.KOREA).toInstant(),
                day.plusDays(1).atStartOfDay(ClockConfig.KOREA).toInstant());
    }
}
