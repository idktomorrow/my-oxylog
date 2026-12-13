package com.myoxylog.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The one source of "now". Inject {@link Clock} instead of calling {@code Instant.now()} so tests
 * can swap in a clock they control. Dates are split by Korean time.
 */
@Configuration(proxyBeanMethods = false)
public class ClockConfig {

    public static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    @Bean
    Clock clock() {
        return Clock.system(KOREA);
    }
}
