package com.myoxylog.chart;

import java.time.LocalDate;
import java.util.List;

/** Chart data for the days from..to (Korean dates, both included). Records only; no ratings. */
public record ChartData(LocalDate from, LocalDate to, List<ChartPoint> points, List<ChartDay> days) {}
