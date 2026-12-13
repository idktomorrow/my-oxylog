package com.myoxylog.calendar;

import java.time.YearMonth;
import java.util.List;

/** One month of the calendar (달력): only the days that have readings, in date order. */
public record CalendarMonth(YearMonth month, List<CalendarDay> days) {}
