package com.myoxylog.recognition;

import java.util.Optional;

/**
 * Limits checked right before every recognition (인식 한도), so AI costs cannot run away. Implemented
 * in the quota package from {@link RecognitionHistory}.
 */
public interface RecognitionLimits {

    enum Reached {
        /** This account used all of today's recognitions (Korean day). */
        DAILY,
        /** This month's AI cost for all accounts reached the cap (Korean calendar month). */
        MONTHLY
    }

    /** The limit that stops a new recognition for this account now, if any. */
    Optional<Reached> reached(long accountId);
}
