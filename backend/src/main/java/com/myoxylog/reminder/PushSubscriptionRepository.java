package com.myoxylog.reminder;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class PushSubscriptionRepository {

    private final JdbcClient jdbc;

    PushSubscriptionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Saves the phone for this account. A phone that was someone else's now belongs to this login. */
    void save(long accountId, String endpoint, String p256dh, String auth, Instant now) {
        jdbc.sql("""
                insert into push_subscription (account_id, endpoint, p256dh, auth, created_at)
                values (?, ?, ?, ?, ?)
                on conflict (endpoint) do update
                set account_id = excluded.account_id, p256dh = excluded.p256dh, auth = excluded.auth
                """)
                .params(accountId, endpoint, p256dh, auth, Timestamp.from(now))
                .update();
    }

    void delete(long accountId, String endpoint) {
        jdbc.sql("delete from push_subscription where account_id = ? and endpoint = ?")
                .params(accountId, endpoint)
                .update();
    }

    void delete(long id) {
        jdbc.sql("delete from push_subscription where id = ?").param(id).update();
    }

    List<PushSubscription> forAccount(long accountId) {
        return jdbc.sql("select id, account_id, endpoint, p256dh, auth from push_subscription where account_id = ?")
                .param(accountId)
                .query(PushSubscription.class)
                .list();
    }
}
