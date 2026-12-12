package com.myoxylog.chart;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class ChartRepository {

    private final JdbcClient jdbc;

    ChartRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Confirmed vitals of one account with from <= measured_at < to, oldest first. */
    List<ChartPoint> pointsBetween(long accountId, Instant from, Instant to) {
        return jdbc.sql("""
                select measured_at, spo2, pulse from reading
                where account_id = ? and measured_at >= ? and measured_at < ?
                order by measured_at, id
                """)
                .params(accountId, Timestamp.from(from), Timestamp.from(to))
                .query(ChartPoint.class)
                .list();
    }
}
