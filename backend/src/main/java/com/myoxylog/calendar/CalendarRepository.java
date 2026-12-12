package com.myoxylog.calendar;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class CalendarRepository {

    private final JdbcClient jdbc;

    CalendarRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Korean days with readings in from <= measured_at < to, with the latest photo of each day. */
    List<CalendarDay> daysBetween(long accountId, Instant from, Instant to) {
        return jdbc.sql("""
                select (measured_at at time zone 'Asia/Seoul')::date as date,
                       count(*) as reading_count,
                       (array_agg(photo_id order by measured_at desc, id desc)
                            filter (where photo_id is not null))[1] as thumbnail_photo_id
                from reading
                where account_id = ? and measured_at >= ? and measured_at < ?
                group by 1
                order by 1
                """)
                .params(accountId, Timestamp.from(from), Timestamp.from(to))
                .query(CalendarDay.class)
                .list();
    }
}
