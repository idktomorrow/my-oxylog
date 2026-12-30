package com.myoxylog.summary;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.myoxylog.reading.Reading;

/**
 * 진료용 요약: the readings of the days from..to (Korean dates, both included), gathered to show at a
 * doctor's visit. Plain counts, lowest, average and highest only; no ratings of any kind.
 */
public record VisitSummary(
        String username,
        LocalDate from,
        LocalDate to,
        int daysWithReadings,
        Stats overall,
        List<Day> days,
        List<Reading> readings) {

    /** All values are null when there is no reading. Averages are rounded to one decimal place. */
    public record Stats(
            int count,
            Integer spo2Minimum,
            BigDecimal spo2Average,
            Integer spo2Maximum,
            Integer pulseMinimum,
            BigDecimal pulseAverage,
            Integer pulseMaximum) {}

    /** One Korean day, also on days without readings (count 0). */
    public record Day(LocalDate date, Stats stats) {}
}
