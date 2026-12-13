package com.myoxylog.recognition;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Component;

/**
 * Read-only view of past recognitions, for limits. Only calls that reached the provider (they have a
 * model) are counted: a call that never got there cost nothing.
 */
@Component
public class RecognitionHistory {

    private final RecognitionRepository repository;

    RecognitionHistory(RecognitionRepository repository) {
        this.repository = repository;
    }

    /** Recognitions created at or after {@code since}, per model, with their tokens. */
    public List<RecognitionUsage> usageSince(Instant since) {
        return repository.usageSince(since);
    }

    /** How many recognitions this account made at or after {@code since}. */
    public long countForAccountSince(long accountId, Instant since) {
        return repository.countForAccountSince(accountId, since);
    }
}
