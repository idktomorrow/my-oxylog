package com.myoxylog.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Forgets wrong login attempts after {@link #FORGET_AFTER} without another one (unless the username
 * is locked right now), so the table of typed usernames does not grow forever.
 */
@Component
class LoginFailureCleanup {

    static final Duration FORGET_AFTER = Duration.ofDays(1);
    private static final Logger log = LoggerFactory.getLogger(LoginFailureCleanup.class);

    private final LoginLockout lockout;
    private final Clock clock;

    LoginFailureCleanup(LoginLockout lockout, Clock clock) {
        this.lockout = lockout;
        this.clock = clock;
    }

    @Scheduled(initialDelayString = "PT15M", fixedDelayString = "PT1H")
    void removeOld() {
        Instant now = clock.instant();
        int removed = lockout.forgetFailuresBefore(now.minus(FORGET_AFTER), now);
        if (removed > 0) {
            log.info("Forgot {} old wrong-login record(s)", removed);
        }
    }
}
