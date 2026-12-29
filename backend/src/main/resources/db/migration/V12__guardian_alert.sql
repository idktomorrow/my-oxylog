-- 보호자 알림 (guardian alert): tells an admin's phone when an account they made has gone without
-- readings since yesterday. Off unless the admin turns it on.

-- One row per admin who turned it on (or turned it on and off again).
create table guardian_alert (
    admin_id  bigint   primary key references account (id) on delete cascade,
    enabled   boolean  not null default false
);

-- The Korean day the admin was last told about this account, so it goes out at most once a day.
create table guardian_alert_sent (
    account_id    bigint  primary key references account (id) on delete cascade,
    last_sent_on  date    not null
);
