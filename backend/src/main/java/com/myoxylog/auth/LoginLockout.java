package com.myoxylog.auth;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Blocks logins for a username for {@link #LOCK_DURATION} after {@link #MAX_FAILURES} wrong
 * attempts in a row. Tracked by the typed username, whether or not such an account exists.
 */
@Component
class LoginLockout {

    static final int MAX_FAILURES = 5;
    static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    private final JdbcClient jdbc;
    private final Clock clock;

    LoginLockout(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Returns until when the username is locked, if it is locked right now. */
    Optional<Instant> lockedUntil(String username) {
        return jdbc.sql("select locked_until from login_failure where username = ? and locked_until > ?")
                .params(username, Timestamp.from(clock.instant()))
                .query(Timestamp.class)
                .optional()
                .map(Timestamp::toInstant);
    }

    /**
     * Counts a wrong attempt and returns until when the username is now locked, if this attempt
     * locked it. Call only when {@link #lockedUntil} is empty; an expired lock starts a fresh count.
     */
    Optional<Instant> recordFailure(String username) {
        Instant now = clock.instant();
        return jdbc.sql("""
                insert into login_failure (username, failed_count, locked_until, last_failed_at)
                values (:username, 1, null, :now)
                on conflict (username) do update set
                    last_failed_at = :now,
                    failed_count = case when login_failure.locked_until is null
                                        then login_failure.failed_count + 1 else 1 end,
                    locked_until = case when login_failure.locked_until is null
                                             and login_failure.failed_count + 1 >= :maxFailures
                                        then cast(:lockUntil as timestamptz) else null end
                returning locked_until
                """)
                .param("username", username)
                .param("maxFailures", MAX_FAILURES)
                .param("lockUntil", Timestamp.from(now.plus(LOCK_DURATION)))
                .param("now", Timestamp.from(now))
                .query((rs, row) -> Optional.ofNullable(rs.getTimestamp(1)).map(Timestamp::toInstant))
                .single();
    }

    /** Plain-Korean message telling when the user can try again, in the clock's (Korea) time. */
    String lockedMessage(Instant until) {
        var exact = until.atZone(clock.getZone());
        var time = exact.truncatedTo(ChronoUnit.MINUTES);
        if (time.isBefore(exact)) {
            time = time.plusMinutes(1);
        }
        boolean tomorrow = time.toLocalDate().isAfter(clock.instant().atZone(clock.getZone()).toLocalDate());
        int hour = time.getHour();
        String half = hour < 12 ? "오전" : "오후";
        int hour12 = hour % 12 == 0 ? 12 : hour % 12;
        return "비밀번호를 여러 번 틀려서 잠시 막아 두었어요. "
                + (tomorrow ? "내일 " : "") + half + " " + hour12 + "시 " + time.getMinute() + "분부터 다시 할 수 있어요.";
    }

    /** Removes records whose last wrong attempt is before {@code before}, except locks still running. */
    int forgetFailuresBefore(Instant before, Instant now) {
        return jdbc.sql("""
                delete from login_failure
                where last_failed_at < ? and (locked_until is null or locked_until <= ?)
                """)
                .params(Timestamp.from(before), Timestamp.from(now))
                .update();
    }

    void recordSuccess(String username) {
        jdbc.sql("delete from login_failure where username = ?").param(username).update();
    }
}
