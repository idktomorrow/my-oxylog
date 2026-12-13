-- Consecutive failed logins per typed username (not per account row), so unknown usernames
-- lock exactly like real ones and the response never reveals whether an account exists.
create table login_failure (
    username     text        primary key,
    failed_count integer     not null,
    locked_until timestamptz
);
