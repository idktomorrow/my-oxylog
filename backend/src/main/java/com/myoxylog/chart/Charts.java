package com.myoxylog.chart;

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

/** Builds chart data: every reading, plus each Korean day's plain average and minimum. */
@Service
class Charts {

    private final ChartRepository repository;
    private final Clock clock;

    Charts(ChartRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** The last {@code dayCount} Korean days, today included. */
    ChartData lastDays(long accountId, int dayCount) {
        LocalDate to = LocalDate.now(clock.withZone(ClockConfig.KOREA));
        LocalDate from = to.minusDays(dayCount - 1L);
        List<ChartPoint> points = repository.pointsBetween(accountId,
                from.atStartOfDay(ClockConfig.KOREA).toInstant(),
                to.plusDays(1).atStartOfDay(ClockConfig.KOREA).toInstant());

        Map<LocalDate, List<ChartPoint>> byDay = points.stream()
                .collect(Collectors.groupingBy(p -> LocalDate.ofInstant(p.measuredAt(), ClockConfig.KOREA)));
        List<ChartDay> days = new ArrayList<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            days.add(summarize(day, byDay.getOrDefault(day, List.of())));
        }
        return new ChartData(from, to, points, days);
    }

    private static ChartDay summarize(LocalDate day, List<ChartPoint> points) {
        if (points.isEmpty()) {
            return new ChartDay(day, null, null, null, null);
        }
        return new ChartDay(day,
                average(points, ChartPoint::spo2), minimum(points, ChartPoint::spo2),
                average(points, ChartPoint::pulse), minimum(points, ChartPoint::pulse));
    }

    private static BigDecimal average(List<ChartPoint> points, ToIntFunction<ChartPoint> value) {
        long sum = points.stream().mapToLong(value::applyAsInt).sum();
        return BigDecimal.valueOf(sum).divide(BigDecimal.valueOf(points.size()), 1, RoundingMode.HALF_UP);
    }

    private static int minimum(List<ChartPoint> points, ToIntFunction<ChartPoint> value) {
        return points.stream().mapToInt(value).min().orElseThrow();
    }
}
