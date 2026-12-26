package com.myoxylog.reading;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Writes readings as a CSV file (기록 내보내기) that opens in Excel or a phone's sheet app.
 * It starts with a byte order mark so Excel reads the Korean text as UTF-8.
 */
final class ReadingCsv {

    static final String HEADER = "날짜,시간,산소(%),맥박,관류지수(PI),상황,숨참,산소 착용,메모";

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private ReadingCsv() {}

    static String write(List<Reading> readings, ZoneId zone) {
        var out = new StringBuilder("﻿").append(HEADER).append("\r\n");
        for (Reading r : readings) {
            var at = r.measuredAt().atZone(zone);
            out.append(DATE.format(at)).append(',')
                    .append(TIME.format(at)).append(',')
                    .append(r.spo2()).append(',')
                    .append(r.pulse()).append(',')
                    .append(r.pi() == null ? "" : r.pi().toPlainString()).append(',')
                    .append(label(r.activity())).append(',')
                    .append(label(r.breathlessness())).append(',')
                    .append(r.oxygenInUse() == null ? "" : r.oxygenInUse() ? "예" : "아니요").append(',')
                    .append(text(r.memo()))
                    .append("\r\n");
        }
        return out.toString();
    }

    private static String label(Activity a) {
        if (a == null) return "";
        return switch (a) {
            case REST -> "휴식";
            case DAILY_LIFE -> "일상생활";
            case AFTER_EXERCISE -> "운동·걷기 후";
            case AFTER_WAKING -> "자고 일어나서";
        };
    }

    private static String label(Breathlessness b) {
        if (b == null) return "";
        return switch (b) {
            case NONE -> "평범";
            case SLIGHT -> "약간 숨참";
            case MODERATE -> "숨참";
            case SEVERE -> "많이 숨참";
        };
    }

    /** Quotes free text, and keeps a sheet app from running it as a formula. */
    private static String text(String value) {
        if (value == null || value.isEmpty()) return "";
        String safe = "=+-@\t\r".indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
        return '"' + safe.replace("\"", "\"\"") + '"';
    }
}
