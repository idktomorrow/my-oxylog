package com.myoxylog.account;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class AccountRepository {

    private final JdbcClient jdbc;

    AccountRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Account> findByUsername(String username) {
        return jdbc.sql("select id, username, password_hash, role from account where username = ?")
                .param(username)
                .query(Account.class)
                .optional();
    }

    public Optional<Account> findById(long id) {
        return jdbc.sql("select id, username, password_hash, role from account where id = ?")
                .param(id)
                .query(Account.class)
                .optional();
    }

    public void insert(String username, String passwordHash, Role role, Instant createdAt) {
        jdbc.sql("""
                insert into account (username, password_hash, role, created_at)
                values (?, ?, ?, ?)
                """)
                .params(username, passwordHash, role.name(), java.sql.Timestamp.from(createdAt))
                .update();
    }

    /** Creates a USER account on behalf of an admin. Empty if the username is already taken. */
    public Optional<Account> insertManaged(String username, String passwordHash, long createdBy, Instant createdAt) {
        return jdbc.sql("""
                insert into account (username, password_hash, role, created_at, created_by)
                values (?, ?, 'USER', ?, ?)
                on conflict (username) do nothing
                returning id, username, password_hash, role
                """)
                .params(username, passwordHash, Timestamp.from(createdAt), createdBy)
                .query(Account.class)
                .optional();
    }

    /** Accounts the given admin created, by username. */
    public List<Account> findManagedBy(long adminId) {
        return jdbc.sql("select id, username, password_hash, role from account where created_by = ? order by username")
                .param(adminId)
                .query(Account.class)
                .list();
    }

    /**
     * The account, if the given admin created it. This is the single rule for "may this admin see
     * (read-only) this account and its data": readings, photos and password reset all go through it.
     */
    public Optional<Account> findManaged(long adminId, long accountId) {
        return jdbc.sql("select id, username, password_hash, role from account where id = ? and created_by = ?")
                .params(accountId, adminId)
                .query(Account.class)
                .optional();
    }

    public void updatePasswordHash(long accountId, String passwordHash) {
        jdbc.sql("update account set password_hash = ? where id = ?").params(passwordHash, accountId).update();
    }
}
