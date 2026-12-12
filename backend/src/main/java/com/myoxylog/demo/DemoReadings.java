package com.myoxylog.demo;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.myoxylog.config.ClockConfig;

/**
 * Makes up the demo account's readings: plausible-looking but entirely invented numbers, generated
 * here in code (never copied from anyone's records). The same seed gives the same pattern on every
 * reset, placed relative to the day of the reset.
 */
final class DemoReadings {

    private static final long SEED = 20260101L;
    private static final String[] ACTIVITIES = {"REST", "DAILY_LIFE", "AFTER_EXERCISE", "AFTER_WAKING"};
    private static final LocalTime[] SLOTS = {LocalTime.of(7, 20), LocalTime.of(13, 10), LocalTime.of(20, 40)};

    private DemoReadings() {}

    record Seed(Instant measuredAt, int spo2, int pulse, BigDecimal pi, String activity,
                String breathlessness, Boolean oxygenInUse, boolean withPhoto) {}

    /** Readings for the {@code days} days up to {@code today}, only those before {@code now}. */
    static List<Seed> generate(LocalDate today, int days, Instant now) {
        var random = new Random(SEED);
        var seeds = new ArrayList<Seed>();
        for (int back = days - 1; back >= 0; back--) {
            LocalDate date = today.minusDays(back);
            boolean skipDay = random.nextInt(7) == 0 && back != 0;
            int count = 1 + random.nextInt(3);
            boolean photoToday = random.nextInt(3) == 0 || back == 0;
            if (skipDay) {
                continue;
            }
            for (int i = 0; i < count; i++) {
                LocalTime time = SLOTS[i].plusMinutes(random.nextInt(50) - 25);
                Instant at = date.atTime(time).atZone(ClockConfig.KOREA).toInstant();
                String activity = i == 0 && random.nextBoolean() ? "AFTER_WAKING" : ACTIVITIES[random.nextInt(ACTIVITIES.length)];
                boolean exercised = activity.equals("AFTER_EXERCISE");
                int spo2 = clamp(94 + random.nextInt(5) - 2 - (exercised ? 2 + random.nextInt(2) : 0), 88, 99);
                int pulse = clamp(74 + random.nextInt(15) - 7 + (exercised ? 14 + random.nextInt(8) : 0), 58, 120);
                BigDecimal pi = random.nextInt(5) == 0 ? null : BigDecimal.valueOf(15 + random.nextInt(35), 1);
                String breathlessness = random.nextInt(4) == 0 ? null
                        : exercised ? (random.nextBoolean() ? "SLIGHT" : "MODERATE")
                        : (random.nextInt(4) == 0 ? "SLIGHT" : "NONE");
                Boolean oxygen = random.nextInt(5) == 0 ? null : random.nextInt(3) == 0;
                if (at.isBefore(now)) {
                    seeds.add(new Seed(at, spo2, pulse, pi, random.nextBoolean() ? activity : null,
                            breathlessness, oxygen, photoToday && i == 0));
                }
            }
        }
        return seeds;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
