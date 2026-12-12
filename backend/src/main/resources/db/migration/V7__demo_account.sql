-- 체험 계정 (demo account): the one shared account portfolio visitors log into with a button.
-- It holds synthetic data only. At most one account is the demo account.
alter table account add column demo boolean not null default false;

create unique index account_single_demo_idx on account (demo) where demo;
