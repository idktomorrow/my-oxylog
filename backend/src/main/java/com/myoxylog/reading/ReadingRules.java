package com.myoxylog.reading;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;

/**
 * Rejects values that cannot be a real measurement (typos, empty required fields). These are
 * plausibility limits for input only, never medical judgment: the app does not rate the values.
 */
final class ReadingRules {

    /** A phone clock can run a little ahead of the server's; allow that much. */
    private static final Duration CLOCK_SKEW = Duration.ofMinutes(5);
    private static final BigDecimal PI_MAX = new BigDecimal("30");
    static final int MEMO_MAX = 200;

    private ReadingRules() {}

    static ReadingInput check(OffsetDateTime measuredAt, Integer spo2, Integer pulse, BigDecimal pi,
                              Activity activity, Breathlessness breathlessness, Boolean oxygenInUse,
                              String memo, Instant now) {
        if (spo2 == null || spo2 < 0 || spo2 > 100) {
            throw new InvalidReadingException("산소포화도는 0에서 100 사이 숫자로 넣어 주세요.");
        }
        if (pulse == null || pulse < 1 || pulse > 300) {
            throw new InvalidReadingException("맥박은 1에서 300 사이 숫자로 넣어 주세요.");
        }
        if (pi != null && (pi.signum() < 0 || pi.compareTo(PI_MAX) > 0)) {
            throw new InvalidReadingException("PI는 0에서 30 사이 숫자로 넣어 주세요. 모르면 비워 두세요.");
        }
        if (measuredAt == null) {
            throw new InvalidReadingException("측정 시각을 넣어 주세요.");
        }
        if (measuredAt.toInstant().isAfter(now.plus(CLOCK_SKEW))) {
            throw new InvalidReadingException("측정 시각이 지금보다 뒤예요. 시각을 다시 확인해 주세요.");
        }
        String note = memo == null || memo.isBlank() ? null : memo.strip();
        if (note != null && note.codePointCount(0, note.length()) > MEMO_MAX) {
            throw new InvalidReadingException("메모는 " + MEMO_MAX + "자까지 적을 수 있어요.");
        }
        return new ReadingInput(measuredAt.toInstant(), spo2, pulse, pi,
                activity, breathlessness, oxygenInUse, note);
    }
}
