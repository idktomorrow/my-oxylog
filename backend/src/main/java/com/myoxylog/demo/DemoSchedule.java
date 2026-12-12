package com.myoxylog.demo;

import java.time.Clock;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.myoxylog.auth.LoginSessions;

/**
 * Creates the demo account at start-up, and every night (app.demo.reset-cron, Korean time) puts its
 * synthetic data back, so visitors' edits last at most a day and the dates keep ending at today.
 * Demo logins unused for a day are removed then too, so button presses do not pile up sessions.
 */
@Component
class DemoSchedule implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoSchedule.class);

    private final DemoProperties properties;
    private final DemoAccount demoAccount;
    private final LoginSessions sessions;
    private final Clock clock;

    DemoSchedule(DemoProperties properties, DemoAccount demoAccount, LoginSessions sessions, Clock clock) {
        this.properties = properties;
        this.demoAccount = demoAccount;
        this.sessions = sessions;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (properties.enabled()) {
            demoAccount.ensure();
        }
    }

    @Scheduled(cron = "${app.demo.reset-cron:0 0 4 * * *}", zone = "Asia/Seoul")
    void nightlyReset() {
        if (!properties.enabled()) {
            return;
        }
        demoAccount.reset();
        demoAccount.find().ifPresent(id -> sessions.endUnusedSince(id, clock.instant().minus(Duration.ofDays(1))));
        log.info("Demo account data reset");
    }
}
