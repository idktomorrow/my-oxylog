package com.myoxylog.reading;

import java.math.BigDecimal;
import java.time.Instant;

/** What the user enters for a reading: vitals, time and the optional items. */
record ReadingInput(
        Instant measuredAt,
        int spo2,
        int pulse,
        BigDecimal pi,
        Activity activity,
        Breathlessness breathlessness,
        Boolean oxygenInUse,
        String memo) {}
