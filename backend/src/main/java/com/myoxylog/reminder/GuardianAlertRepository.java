package com.myoxylog.reminder;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class GuardianAlertRepository {

    private final JdbcClient jdbc;

    GuardianAlertRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    boolean enabled(long adminId) {
        return jdbc.sql("select enabled from guardian_alert where admin_id = ?")
                .param(adminId)
                .query(Boolean.class)
                .optional()
                .orElse(false);
    }

    void setEnabled(long adminId, boolean enabled) {
        jdbc.sql("""
                insert into guardian_alert (admin_id, enabled) values (?, ?)
                on conflict (admin_id) do update set enabled = excluded.enabled
                """)
                .params(adminId, enabled)
                .update();
    }

    /** An account an admin with the alert on made, with its newest reading (Korean time it was measured or saved). */
    record Watched(long adminId, long accountId, String username, Instant lastReadingAt) {}

    /**
     * Accounts, made by an admin who turned the alert on, that have readings but none measured or
     * saved since {@code since}, and were not already alerted about on {@code today}.
     */
    List<Watched> quietSince(Instant since, LocalDate today) {
        return jdbc.sql("""
                select a.created_by as admin_id, a.id as account_id, a.username,
                       max(greatest(r.measured_at, r.created_at)) as last_reading_at
                from account a
                join guardian_alert g on g.admin_id = a.created_by and g.enabled
                join reading r on r.account_id = a.id
                left join guardian_alert_sent s on s.account_id = a.id
                where not a.demo and (s.last_sent_on is null or s.last_sent_on < ?)
                group by a.created_by, a.id, a.username
                having max(greatest(r.measured_at, r.created_at)) < ?
                order by a.username
                """)
                .params(today, Timestamp.from(since))
                .query((rs, row) -> new Watched(rs.getLong("admin_id"), rs.getLong("account_id"),
                        rs.getString("username"), rs.getTimestamp("last_reading_at").toInstant()))
                .list();
    }

    /** Marks the account as alerted about today. False when another run already did. */
    boolean claim(long accountId, LocalDate today) {
        return jdbc.sql("""
                insert into guardian_alert_sent (account_id, last_sent_on) values (?, ?)
                on conflict (account_id) do update set last_sent_on = excluded.last_sent_on
                where guardian_alert_sent.last_sent_on < excluded.last_sent_on
                """)
                .params(accountId, today)
                .update() == 1;
    }
}
