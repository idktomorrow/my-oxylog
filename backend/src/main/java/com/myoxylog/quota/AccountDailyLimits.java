package com.myoxylog.quota;

import java.util.OptionalInt;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * An account's own daily recognition limit, stored on the account. Accounts without one use
 * {@code app.quota.daily-limit}. The demo account gets its smaller limit through {@link #set}.
 */
@Repository
public class AccountDailyLimits {

    private final JdbcClient jdbc;

    AccountDailyLimits(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Gives the account its own limit per Korean day; {@code null} goes back to the default. */
    public void set(long accountId, Integer dailyLimit) {
        jdbc.sql("update account set recognition_daily_limit = ? where id = ?")
                .params(dailyLimit, accountId)
                .update();
    }

    OptionalInt find(long accountId) {
        Integer limit = jdbc.sql("select recognition_daily_limit from account where id = ?")
                .param(accountId)
                .query((rs, row) -> (Integer) rs.getObject(1))
                .optional()
                .orElse(null);
        return limit == null ? OptionalInt.empty() : OptionalInt.of(limit);
    }
}
