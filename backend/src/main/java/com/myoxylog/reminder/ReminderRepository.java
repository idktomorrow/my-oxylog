package com.myoxylog.reminder;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class ReminderRepository {

    private final JdbcClient jdbc;

    ReminderRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    List<LocalTime> times(long accountId) {
        return jdbc.sql("select at_time from reminder_time where account_id = ? order by at_time")
                .param(accountId)
                .query(LocalTime.class)
                .list();
    }

    /** Sets the account's times. Times that stay keep their "already sent today" mark. */
    @Transactional
    void replaceTimes(long accountId, List<LocalTime> times) {
        for (LocalTime old : times(accountId)) {
            if (!times.contains(old)) {
                jdbc.sql("delete from reminder_time where account_id = ? and at_time = ?")
                        .params(accountId, old)
                        .update();
            }
        }
        for (LocalTime t : times) {
            jdbc.sql("insert into reminder_time (account_id, at_time) values (?, ?) on conflict do nothing")
                    .params(accountId, t)
                    .update();
        }
    }

    record Due(long accountId, LocalTime atTime) {}

    /** Times between {@code from} (exclusive) and {@code to} (inclusive) not yet sent on {@code today}. */
    List<Due> due(LocalDate today, LocalTime from, LocalTime to) {
        return jdbc.sql("""
                select account_id, at_time from reminder_time
                where at_time > ? and at_time <= ? and (last_sent_on is null or last_sent_on < ?)
                """)
                .params(from, to, today)
                .query(Due.class)
                .list();
    }

    /** Marks one time as handled today. False when another run already did. */
    boolean claim(Due due, LocalDate today) {
        return jdbc.sql("""
                update reminder_time set last_sent_on = ?
                where account_id = ? and at_time = ? and (last_sent_on is null or last_sent_on < ?)
                """)
                .params(today, due.accountId(), due.atTime(), today)
                .update() == 1;
    }

    /** Whether the account saved a reading, or one measured, since {@code since}. */
    boolean recordedSince(long accountId, Instant since) {
        return jdbc.sql("""
                select exists (select 1 from reading where account_id = ? and (created_at >= ? or measured_at >= ?))
                """)
                .params(accountId, Timestamp.from(since), Timestamp.from(since))
                .query(Boolean.class)
                .single();
    }
}
