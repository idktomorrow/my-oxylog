package com.myoxylog.demo;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Component;

/**
 * Counts demo button presses per client address over the last hour, in memory (a restart forgets
 * them, which is fine for this). Bounded: addresses with no press in the last hour are dropped.
 */
@Component
public class DemoLoginLimiter {

    static final Duration WINDOW = Duration.ofHours(1);
    private static final int PRUNE_ABOVE = 1_000;

    private final Map<String, ArrayDeque<Instant>> presses = new HashMap<>();
    private final DemoProperties properties;
    private final Clock clock;

    DemoLoginLimiter(DemoProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    /** Counts a press from this address; false when it already pressed too often this hour. */
    synchronized boolean tryPress(String address) {
        Instant now = clock.instant();
        Instant windowStart = now.minus(WINDOW);
        if (presses.size() > PRUNE_ABOVE) {
            presses.values().removeIf(times -> {
                dropBefore(times, windowStart);
                return times.isEmpty();
            });
        }
        var times = presses.computeIfAbsent(address, a -> new ArrayDeque<>());
        dropBefore(times, windowStart);
        if (times.size() >= properties.loginsPerIpPerHour()) {
            return false;
        }
        times.addLast(now);
        return true;
    }

    /** Forgets every press. For tests, which share one running app. */
    public synchronized void forgetAll() {
        presses.clear();
    }

    private static void dropBefore(ArrayDeque<Instant> times, Instant windowStart) {
        while (!times.isEmpty() && !times.peekFirst().isAfter(windowStart)) {
            times.removeFirst();
        }
    }
}
