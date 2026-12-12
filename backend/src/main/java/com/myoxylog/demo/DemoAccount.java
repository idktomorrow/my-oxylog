package com.myoxylog.demo;

import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.myoxylog.config.ClockConfig;
import com.myoxylog.photo.StoredPhotos;
import com.myoxylog.quota.AccountDailyLimits;

/**
 * The one shared demo account. It is created on first use with synthetic data, and {@link #reset}
 * puts that data back to its first state (relative to today), whatever visitors changed.
 */
@Service
class DemoAccount {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcClient jdbc;
    private final DemoProperties properties;
    private final PasswordEncoder passwordEncoder;
    private final AccountDailyLimits dailyLimits;
    private final StoredPhotos photos;
    private final Clock clock;

    DemoAccount(JdbcClient jdbc, DemoProperties properties, PasswordEncoder passwordEncoder,
                AccountDailyLimits dailyLimits, StoredPhotos photos, Clock clock) {
        this.jdbc = jdbc;
        this.properties = properties;
        this.passwordEncoder = passwordEncoder;
        this.dailyLimits = dailyLimits;
        this.photos = photos;
        this.clock = clock;
    }

    /** The demo account's id, creating and filling it first if it does not exist yet. */
    long ensure() {
        Optional<Long> existing = find();
        if (existing.isPresent()) {
            return existing.get();
        }
        Optional<Long> created = jdbc.sql("""
                insert into account (username, password_hash, role, created_at, demo)
                values (?, ?, 'USER', ?, true)
                on conflict do nothing
                returning id
                """)
                .params(properties.username(), unguessablePasswordHash(), Timestamp.from(clock.instant()))
                .query(Long.class)
                .optional();
        if (created.isEmpty()) {
            // Someone else created it at the same moment, or the username belongs to a real account.
            return find().orElseThrow(() -> new IllegalStateException(
                    "Demo username '" + properties.username() + "' is taken by another account; set DEMO_USERNAME."));
        }
        fill(created.get());
        return created.get();
    }

    /** Throws away whatever visitors changed and puts the starting synthetic data back. */
    void reset() {
        long accountId = ensure();
        fill(accountId);
    }

    Optional<Long> find() {
        return jdbc.sql("select id from account where demo").query(Long.class).optional();
    }

    /**
     * Clears the account's readings and photos and puts the synthetic ones back. Recognition history
     * stays, so a reset does not hand out a fresh daily recognition allowance.
     */
    private synchronized void fill(long accountId) {
        jdbc.sql("delete from reading where account_id = ?").param(accountId).update();
        photos.deleteAllOf(accountId);
        dailyLimits.set(accountId, properties.dailyLimit());
        Instant now = clock.instant();
        Timestamp createdAt = Timestamp.from(now);
        for (DemoReadings.Seed seed : DemoReadings.generate(LocalDate.ofInstant(now, ClockConfig.KOREA), properties.days(), now)) {
            Long photoId = seed.withPhoto()
                    ? photos.store(accountId, DemoPhotos.oximeterScreen(seed.spo2(), seed.pulse()))
                    : null;
            jdbc.sql("""
                    insert into reading (account_id, measured_at, spo2, pulse, pi, activity, breathlessness,
                                         oxygen_in_use, photo_id, recognized_spo2, recognized_pulse,
                                         recognized_pi, created_at, updated_at)
                    values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """)
                    .params(accountId, Timestamp.from(seed.measuredAt()), seed.spo2(), seed.pulse(), seed.pi(),
                            seed.activity(), seed.breathlessness(), seed.oxygenInUse(), photoId,
                            photoId == null ? null : seed.spo2(),
                            photoId == null ? null : seed.pulse(),
                            photoId == null ? null : seed.pi(),
                            createdAt, createdAt)
                    .update();
        }
    }

    /** Nobody knows this password, so the demo account can only be entered with the demo button. */
    private String unguessablePasswordHash() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return passwordEncoder.encode(Base64.getEncoder().encodeToString(bytes));
    }
}
