package com.myoxylog.chart;

import java.time.Instant;

/** One reading drawn as a dot on the chart. */
public record ChartPoint(Instant measuredAt, int spo2, int pulse) {}
