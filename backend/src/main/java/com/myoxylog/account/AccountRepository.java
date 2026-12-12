package com.myoxylog.account;

import java.time.Instant;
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
}
