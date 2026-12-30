package com.myoxylog.summary;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.myoxylog.config.ClockConfig;
import com.myoxylog.reading.Reading;
import com.myoxylog.reading.ReadingRepository;
import com.myoxylog.summary.VisitSummary.Day;
import com.myoxylog.summary.VisitSummary.Stats;

@Service
class VisitSummaries {

    private final ReadingRepository readings;
    private final Clock clock;

    VisitSummaries(ReadingRepository readings, Clock clock) {
        this.readings = readings;
        this.clock = clock;
    }

    /** The last {@code dayCount} Korean days, today included. */
    VisitSummary lastDays(long accountId, String username, int dayCount) {
        LocalDate to = LocalDate.now(clock.withZone(ClockConfig.KOREA));
        LocalDate from = to.minusDays(dayCount - 1L);
        List<Reading> all = readings.findBetween(accountId,
                from.atStartOfDay(ClockConfig.KOREA).toInstant(),
                to.plusDays(1).atStartOfDay(ClockConfig.KOREA).toInstant());

        Map<LocalDate, List<Reading>> byDay = all.stream()
                .collect(Collectors.groupingBy(r -> LocalDate.ofInstant(r.measuredAt(), ClockConfig.KOREA)));
        List<Day> days = new ArrayList<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            days.add(new Day(day, stats(byDay.getOrDefault(day, List.of()))));
        }
        return new VisitSummary(username, from, to, byDay.size(), stats(all), days, all);
    }

    static Stats stats(List<Reading> readings) {
        if (readings.isEmpty()) return new Stats(0, null, null, null, null, null, null);
        return new Stats(readings.size(),
                min(readings, Reading::spo2), average(readings, Reading::spo2), max(readings, Reading::spo2),
                min(readings, Reading::pulse), average(readings, Reading::pulse), max(readings, Reading::pulse));
    }

    private static BigDecimal average(List<Reading> readings, ToIntFunction<Reading> value) {
        long sum = readings.stream().mapToLong(value::applyAsInt).sum();
        return BigDecimal.valueOf(sum).divide(BigDecimal.valueOf(readings.size()), 1, RoundingMode.HALF_UP);
    }

    private static int min(List<Reading> readings, ToIntFunction<Reading> value) {
        return readings.stream().mapToInt(value).min().orElseThrow();
    }

    private static int max(List<Reading> readings, ToIntFunction<Reading> value) {
        return readings.stream().mapToInt(value).max().orElseThrow();
    }
}
