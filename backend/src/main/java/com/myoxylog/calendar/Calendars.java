package com.myoxylog.calendar;

import java.time.Clock;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;

import org.springframework.stereotype.Service;

import com.myoxylog.config.ClockConfig;

/** Builds the monthly calendar (달력) of one account, by Korean days. */
@Service
public class Calendars {

    private final CalendarRepository repository;
    private final Clock clock;

    Calendars(CalendarRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /**
     * {@code month} is like 2026-01; null means this month in Korean time.
     *
     * @throws InvalidMonthException when {@code month} is not such a month
     */
    public CalendarMonth month(long accountId, String month) {
        YearMonth ym = month == null ? YearMonth.now(clock.withZone(ClockConfig.KOREA)) : parse(month);
        return new CalendarMonth(ym, repository.daysBetween(accountId,
                ym.atDay(1).atStartOfDay(ClockConfig.KOREA).toInstant(),
                ym.plusMonths(1).atDay(1).atStartOfDay(ClockConfig.KOREA).toInstant()));
    }

    private static YearMonth parse(String month) {
        try {
            return YearMonth.parse(month);
        } catch (DateTimeParseException e) {
            throw new InvalidMonthException();
        }
    }
}
