package com.myoxylog.account;

import java.time.Clock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** Creates the admin account from env vars on start-up, if it does not exist yet. */
@Component
public class AdminAccountInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminAccountInitializer.class);

    private final AdminProperties admin;
    private final AccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    AdminAccountInitializer(AdminProperties admin, AccountRepository accounts,
                            PasswordEncoder passwordEncoder, Clock clock) {
        this.admin = admin;
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        ensureAdminExists();
    }

    public void ensureAdminExists() {
        if (!StringUtils.hasText(admin.username()) || !StringUtils.hasText(admin.password())) {
            log.warn("ADMIN_USERNAME / ADMIN_PASSWORD are not set; no admin account was created.");
            return;
        }
        if (accounts.findByUsername(admin.username()).isPresent()) {
            return;
        }
        accounts.insert(admin.username(), passwordEncoder.encode(admin.password()), Role.ADMIN, clock.instant());
        log.info("Created admin account '{}'.", admin.username());
    }
}
