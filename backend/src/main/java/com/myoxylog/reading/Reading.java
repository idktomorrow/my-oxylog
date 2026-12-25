package com.myoxylog.reading;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * One reading (측정 기록) as returned by the API. Optional fields are null when not given.
 * {@code photoId} is the attached photo, if any. The {@code recognized*} fields are what the AI first
 * read from that photo (인식값); they never change when the reading is edited. {@code memo} is the
 * user's own short note (메모).
 */
public record Reading(
        long id,
        Instant measuredAt,
        int spo2,
        int pulse,
        BigDecimal pi,
        Activity activity,
        Breathlessness breathlessness,
        Boolean oxygenInUse,
        Long photoId,
        Integer recognizedSpo2,
        Integer recognizedPulse,
        BigDecimal recognizedPi,
        String memo) {}
