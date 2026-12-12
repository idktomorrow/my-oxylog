-- One row per reading (측정 기록). Vitals are what the user confirmed.
-- Photo and recognized vitals (인식값) are added by the photo ticket.
create table reading (
    id             bigserial    primary key,
    account_id     bigint       not null references account (id) on delete cascade,
    measured_at    timestamptz  not null,
    spo2           smallint     not null check (spo2 between 0 and 100),
    pulse          smallint     not null check (pulse between 1 and 300),
    pi             numeric(4,1)          check (pi between 0 and 30),
    activity       text                  check (activity in ('REST', 'DAILY_LIFE', 'AFTER_EXERCISE', 'AFTER_WAKING')),
    breathlessness text                  check (breathlessness in ('NONE', 'SLIGHT', 'MODERATE', 'SEVERE')),
    oxygen_in_use  boolean,
    created_at     timestamptz  not null,
    updated_at     timestamptz  not null
);

create index reading_account_measured_at_idx on reading (account_id, measured_at);
