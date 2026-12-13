package com.myoxylog.quota;

import java.math.BigDecimal;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Recognition limits (인식 한도).
 *
 * @param dailyLimit       recognitions per account per Korean day, for accounts without their own
 *                         limit ({@link AccountDailyLimits})
 * @param monthlyBudgetUsd AI cost cap for all accounts together per Korean calendar month; once this
 *                         month's cost reaches it, nobody gets recognitions until the 1st
 * @param prices           price per model id, used to turn stored token usage into dollars
 */
@ConfigurationProperties("app.quota")
record QuotaProperties(
        @DefaultValue("30") int dailyLimit,
        @DefaultValue("5.00") BigDecimal monthlyBudgetUsd,
        Map<String, ModelPrice> prices) {

    QuotaProperties {
        prices = prices == null ? Map.of() : Map.copyOf(prices);
    }

    /** US dollars per million input / output tokens. */
    record ModelPrice(BigDecimal inputPerMtok, BigDecimal outputPerMtok) {}
}
