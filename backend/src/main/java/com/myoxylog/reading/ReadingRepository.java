package com.myoxylog.reading;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.myoxylog.photo.PhotoAttachments.Attachment;

@Repository
public class ReadingRepository {

    private static final String COLUMNS =
            "id, measured_at, spo2, pulse, pi, activity, breathlessness, oxygen_in_use,"
            + " photo_id, recognized_spo2, recognized_pulse, recognized_pi, memo";

    private final JdbcClient jdbc;

    ReadingRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** {@code photo} may be null (manual entry without a photo). */
    Reading insert(long accountId, ReadingInput in, Attachment photo, Instant now) {
        return jdbc.sql("""
                insert into reading (account_id, measured_at, spo2, pulse, pi, activity, breathlessness,
                                     oxygen_in_use, photo_id, recognized_spo2, recognized_pulse,
                                     recognized_pi, memo, created_at, updated_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                returning %s
                """.formatted(COLUMNS))
                .params(accountId, Timestamp.from(in.measuredAt()), in.spo2(), in.pulse(), in.pi(),
                        nameOf(in.activity()), nameOf(in.breathlessness()), in.oxygenInUse(),
                        photo == null ? null : photo.photoId(),
                        photo == null ? null : photo.recognizedSpo2(),
                        photo == null ? null : photo.recognizedPulse(),
                        photo == null ? null : photo.recognizedPi(),
                        in.memo(), Timestamp.from(now), Timestamp.from(now))
                .query(Reading.class)
                .single();
    }

    /**
     * Replaces the confirmed values of one of the account's own readings. Only the confirmed
     * columns are set, so anything else on the row (such as recognized values) stays as it was.
     * Empty when the reading does not exist or belongs to someone else.
     */
    Optional<Reading> update(long accountId, long id, ReadingInput in, Instant now) {
        return jdbc.sql("""
                update reading
                set measured_at = ?, spo2 = ?, pulse = ?, pi = ?, activity = ?, breathlessness = ?,
                    oxygen_in_use = ?, memo = ?, updated_at = ?
                where id = ? and account_id = ?
                returning %s
                """.formatted(COLUMNS))
                .params(Timestamp.from(in.measuredAt()), in.spo2(), in.pulse(), in.pi(),
                        nameOf(in.activity()), nameOf(in.breathlessness()), in.oxygenInUse(),
                        in.memo(), Timestamp.from(now), id, accountId)
                .query(Reading.class)
                .optional();
    }

    /** One of the account's own readings. Empty when it does not exist or is someone else's. */
    Optional<Reading> findOwned(long accountId, long id) {
        return jdbc.sql("select %s from reading where id = ? and account_id = ?".formatted(COLUMNS))
                .params(id, accountId)
                .query(Reading.class)
                .optional();
    }

    /** Deletes one of the account's own readings. False when it does not exist or is someone else's. */
    boolean delete(long accountId, long id) {
        return jdbc.sql("delete from reading where id = ? and account_id = ?")
                .params(id, accountId)
                .update() == 1;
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

    /** Every reading of one account, oldest first (기록 내보내기). */
    List<Reading> findAll(long accountId) {
        return jdbc.sql("""
                select %s from reading
                where account_id = ?
                order by measured_at, id
                """.formatted(COLUMNS))
                .params(accountId)
                .query(Reading.class)
                .list();
    }

    private static String nameOf(Enum<?> value) {
        return value == null ? null : value.name();
    }
}
