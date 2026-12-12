package com.myoxylog.recognition;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class RecognitionRepository {

    private final JdbcClient jdbc;

    RecognitionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    void insert(long accountId, long photoId, String provider, TokenUsage usage, RecognizedVitals vitals,
                Instant now) {
        jdbc.sql("""
                insert into recognition (account_id, photo_id, provider, model, outcome, spo2, pulse, pi,
                                         input_tokens, output_tokens, created_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """)
                .params(accountId, photoId, provider,
                        usage == null ? null : usage.model(),
                        vitals.outcome().name(), vitals.spo2(), vitals.pulse(), vitals.pi(),
                        usage == null ? 0 : usage.inputTokens(),
                        usage == null ? 0 : usage.outputTokens(),
                        Timestamp.from(now))
                .update();
    }

    List<RecognitionUsage> usageSince(Instant since) {
        return jdbc.sql("""
                select model, count(*) as recognitions,
                       sum(input_tokens) as input_tokens, sum(output_tokens) as output_tokens
                from recognition
                where created_at >= ? and model is not null
                group by model
                order by model
                """)
                .param(Timestamp.from(since))
                .query(RecognitionUsage.class)
                .list();
    }

    long countForAccountSince(long accountId, Instant since) {
        return jdbc.sql("""
                select count(*) from recognition
                where account_id = ? and created_at >= ? and model is not null
                """)
                .params(accountId, Timestamp.from(since))
                .query(Long.class)
                .single();
    }

    long attemptsSince(long accountId, Instant since) {
        return jdbc.sql("select count(*) from recognition where account_id = ? and created_at >= ?")
                .params(accountId, Timestamp.from(since))
                .query(Long.class)
                .single();
    }

    Optional<RecognizedVitals> latestFor(long photoId) {
        return jdbc.sql("""
                select outcome, spo2, pulse, pi from recognition
                where photo_id = ?
                order by created_at desc, id desc
                limit 1
                """)
                .param(photoId)
                .query(RecognizedVitals.class)
                .optional();
    }
}
