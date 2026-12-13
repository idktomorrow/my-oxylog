package com.myoxylog.recognition;

import java.math.BigDecimal;

/** What the AI read (인식값). Each value is null when it could not be read. */
public record RecognitionResult(Integer spo2, Integer pulse, BigDecimal pi, TokenUsage usage) {

    public boolean readNothing() {
        return spo2 == null && pulse == null && pi == null;
    }
}
