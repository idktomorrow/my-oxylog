package com.myoxylog.reading;

import java.math.BigDecimal;
import java.time.Instant;

/** One reading (측정 기록) as returned by the API. Optional fields are null when not given. */
public record Reading(
        long id,
        Instant measuredAt,
        int spo2,
        int pulse,
        BigDecimal pi,
        Activity activity,
        Breathlessness breathlessness,
        Boolean oxygenInUse) {}
