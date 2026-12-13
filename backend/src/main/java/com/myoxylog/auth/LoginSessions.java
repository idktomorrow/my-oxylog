package com.myoxylog.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.myoxylog.account.Role;

/**
 * Login sessions stored in PostgreSQL. A session stays valid while it is used at least once every
 * {@code app.session.idle-timeout} (90 days); each use pushes the deadline forward.
 */
@Component
public class LoginSessions {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcClient jdbc;
    private final Clock clock;
    private final SessionProperties properties;

    LoginSessions(JdbcClient jdbc, Clock clock, SessionProperties properties) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.properties = properties;
    }

    /** Starts a session and returns the token to put in the cookie. */
    public String start(long accountId) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Timestamp now = Timestamp.from(clock.instant());
        jdbc.sql("insert into login_session (token_hash, account_id, created_at, last_used_at) values (?, ?, ?, ?)")
                .params(hash(token), accountId, now, now)
                .update();
        return token;
    }

    /** Returns the session's user if the token is valid, and marks the session as used now. */
    @Transactional
    public Optional<CurrentUser> use(String token) {
        Instant now = clock.instant();
        Instant oldestAllowedUse = now.minus(properties.idleTimeout());
        String tokenHash = hash(token);
        Optional<CurrentUser> user = jdbc.sql("""
                select a.id, a.username, a.role, a.demo
                from login_session s join account a on a.id = s.account_id
                where s.token_hash = ? and s.last_used_at > ?
                """)
                .params(tokenHash, Timestamp.from(oldestAllowedUse))
                .query((rs, row) -> new CurrentUser(rs.getLong(1), rs.getString(2), Role.valueOf(rs.getString(3)),
                        rs.getBoolean(4)))
                .optional();
        if (user.isPresent()) {
            jdbc.sql("update login_session set last_used_at = ? where token_hash = ?")
                    .params(Timestamp.from(now), tokenHash)
                    .update();
        } else {
            jdbc.sql("delete from login_session where token_hash = ?").param(tokenHash).update();
        }
        return user;
    }

    public void end(String token) {
        jdbc.sql("delete from login_session where token_hash = ?").param(hash(token)).update();
    }

    /** Logs the account out on every device. */
    public void endAll(long accountId) {
        jdbc.sql("delete from login_session where account_id = ?").param(accountId).update();
    }

    /** Ends the account's sessions not used since {@code before} (the shared demo account's leftovers). */
    public void endUnusedSince(long accountId, Instant before) {
        jdbc.sql("delete from login_session where account_id = ? and last_used_at < ?")
                .params(accountId, Timestamp.from(before))
                .update();
    }

    /** Ends the account's sessions beyond the {@code keep} most recently used (the shared demo account). */
    public void keepMostRecent(long accountId, int keep) {
        jdbc.sql("""
                delete from login_session
                where account_id = :account and token_hash not in (
                    select token_hash from login_session where account_id = :account
                    order by last_used_at desc, created_at desc
                    limit :keep)
                """)
                .param("account", accountId)
                .param("keep", keep)
                .update();
    }

    private static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
