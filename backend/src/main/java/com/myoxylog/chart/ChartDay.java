package com.myoxylog.chart;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One Korean day on the chart. All values are null on a day without readings, so the chart shows a
 * gap instead of joining the line across it. Averages are rounded to one decimal place.
 */
public record ChartDay(
        LocalDate date,
        BigDecimal spo2Average,
        Integer spo2Minimum,
        BigDecimal pulseAverage,
        Integer pulseMinimum) {}
