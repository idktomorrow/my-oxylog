package com.myoxylog.reading;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class ReadingRepository {

    private static final String COLUMNS =
            "id, measured_at, spo2, pulse, pi, activity, breathlessness, oxygen_in_use";

    private final JdbcClient jdbc;

    ReadingRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Reading insert(long accountId, ReadingInput in, Instant now) {
        return jdbc.sql("""
                insert into reading (account_id, measured_at, spo2, pulse, pi, activity, breathlessness,
                                     oxygen_in_use, created_at, updated_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                returning %s
                """.formatted(COLUMNS))
                .params(accountId, Timestamp.from(in.measuredAt()), in.spo2(), in.pulse(), in.pi(),
                        nameOf(in.activity()), nameOf(in.breathlessness()), in.oxygenInUse(),
                        Timestamp.from(now), Timestamp.from(now))
                .query(Reading.class)
                .single();
    }

    /** Readings of one account with from <= measured_at < to, oldest first. */
    public List<Reading> findBetween(long accountId, Instant from, Instant to) {
        return jdbc.sql("""
                select %s from reading
                where account_id = ? and measured_at >= ? and measured_at < ?
                order by measured_at, id
                """.formatted(COLUMNS))
                .params(accountId, Timestamp.from(from), Timestamp.from(to))
                .query(Reading.class)
                .list();
    }

    private static String nameOf(Enum<?> value) {
        return value == null ? null : value.name();
    }
}
