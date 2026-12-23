-- 기록 알림 (reminders): times of day the user chose, and the phones that receive them (web push).

-- Times the account wants a reminder, Korean time. last_sent_on: the Korean day it last went out.
create table reminder_time (
    account_id   bigint  not null references account (id) on delete cascade,
    at_time      time    not null,
    last_sent_on date,
    primary key (account_id, at_time)
);

-- One row per phone or browser that turned reminders on. The endpoint is the push service's
-- address for that browser; p256dh and auth are the browser's keys to encrypt the message with.
create table push_subscription (
    id          bigserial    primary key,
    account_id  bigint       not null references account (id) on delete cascade,
    endpoint    text         not null unique,
    p256dh      text         not null,
    auth        text         not null,
    created_at  timestamptz  not null
);

create index push_subscription_account_idx on push_subscription (account_id);

-- The server's own key pair for web push (VAPID), made once on first start.
create table push_server_key (
    id           smallint  primary key check (id = 1),
    public_key   text      not null,
    private_key  text      not null
);
