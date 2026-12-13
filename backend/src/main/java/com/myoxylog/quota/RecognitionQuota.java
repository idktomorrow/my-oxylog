package com.myoxylog.quota;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.myoxylog.config.ClockConfig;
import com.myoxylog.recognition.RecognitionHistory;
import com.myoxylog.recognition.RecognitionLimits;
import com.myoxylog.recognition.RecognitionUsage;

/**
 * Checked before each recognition: the account's count today (Korean day) and this Korean calendar
 * month's AI cost for everyone, computed from the stored token usage and the configured prices.
 */
@Component
class RecognitionQuota implements RecognitionLimits {

    private static final Logger log = LoggerFactory.getLogger(RecognitionQuota.class);
    private static final BigDecimal MILLION = BigDecimal.valueOf(1_000_000);

    private final RecognitionHistory history;
    private final AccountDailyLimits accountLimits;
    private final QuotaProperties properties;
    private final Clock clock;

    RecognitionQuota(RecognitionHistory history, AccountDailyLimits accountLimits, QuotaProperties properties,
                     Clock clock) {
        this.history = history;
        this.accountLimits = accountLimits;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public Optional<Reached> reached(long accountId) {
        LocalDate today = LocalDate.now(clock.withZone(ClockConfig.KOREA));
        if (monthCost(today).compareTo(properties.monthlyBudgetUsd()) >= 0) {
            return Optional.of(Reached.MONTHLY);
        }
        int dailyLimit = accountLimits.find(accountId).orElse(properties.dailyLimit());
        var startOfToday = today.atStartOfDay(ClockConfig.KOREA).toInstant();
        if (history.countForAccountSince(accountId, startOfToday) >= dailyLimit) {
            return Optional.of(Reached.DAILY);
        }
        return Optional.empty();
    }

    private BigDecimal monthCost(LocalDate today) {
        var startOfMonth = today.withDayOfMonth(1).atStartOfDay(ClockConfig.KOREA).toInstant();
        BigDecimal total = BigDecimal.ZERO;
        for (RecognitionUsage usage : history.usageSince(startOfMonth)) {
            var price = properties.prices().get(usage.model());
            if (price == null) {
                // Cost unknown, so the cap cannot be kept: stop rather than spend blindly.
                log.error("No price configured for recognition model '{}' (app.quota.prices); "
                        + "recognitions are stopped until one is set", usage.model());
                return properties.monthlyBudgetUsd();
            }
            total = total
                    .add(price.inputPerMtok().multiply(BigDecimal.valueOf(usage.inputTokens())).divide(MILLION))
                    .add(price.outputPerMtok().multiply(BigDecimal.valueOf(usage.outputTokens())).divide(MILLION));
        }
        return total;
    }
}
