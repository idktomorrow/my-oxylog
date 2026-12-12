create table account (
    id            bigserial   primary key,
    username      text        not null unique,
    password_hash text        not null,
    role          text        not null check (role in ('ADMIN', 'USER')),
    created_at    timestamptz not null
);

-- One row per logged-in device. Only a SHA-256 hash of the cookie token is stored.
create table login_session (
    token_hash   text        primary key,
    account_id   bigint      not null references account (id) on delete cascade,
    created_at   timestamptz not null,
    last_used_at timestamptz not null
);

create index login_session_account_id_idx on login_session (account_id);
