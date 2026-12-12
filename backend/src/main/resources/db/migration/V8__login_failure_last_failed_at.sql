-- When the last wrong attempt for a username happened, so old rows can be removed (typed usernames
-- can be anything, so the table would otherwise only grow).
alter table login_failure add column last_failed_at timestamptz not null default now();

create index login_failure_last_failed_at_idx on login_failure (last_failed_at);
