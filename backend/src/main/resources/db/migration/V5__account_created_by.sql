-- Which admin created the account (ADR-0004). An admin may view only the accounts they created.
-- Null for accounts not created through the admin API (the seeded admin itself).
alter table account add column created_by bigint references account (id) on delete set null;

create index account_created_by_idx on account (created_by);
