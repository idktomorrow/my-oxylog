-- 측정 사진 (reading photo). The files live on disk under app.photo.dir; only their paths are here.
-- A photo not attached to a reading is "unconfirmed" and is removed after a while.
create table photo (
    id             bigserial    primary key,
    account_id     bigint       not null references account (id) on delete cascade,
    image_path     text         not null,  -- compressed verification image, relative to app.photo.dir
    thumbnail_path text         not null,  -- small image for lists and the calendar
    created_at     timestamptz  not null
);

create index photo_account_idx on photo (account_id);
create index photo_created_at_idx on photo (created_at);

-- One row per call to the recognition provider, kept even after the photo is gone, so usage and
-- cost can be counted per account and per month.
create table recognition (
    id            bigserial    primary key,
    account_id    bigint       not null references account (id) on delete cascade,
    photo_id      bigint       references photo (id) on delete set null,
    provider      text         not null,
    model         text,
    outcome       text         not null check (outcome in ('RECOGNIZED', 'UNREADABLE', 'UNAVAILABLE')),
    spo2          smallint,
    pulse         smallint,
    pi            numeric(4,1),
    input_tokens  integer      not null default 0,
    output_tokens integer      not null default 0,
    created_at    timestamptz  not null
);

create index recognition_photo_idx on recognition (photo_id);
create index recognition_account_created_at_idx on recognition (account_id, created_at);
create index recognition_created_at_idx on recognition (created_at);

-- A reading may carry its photo and the vitals the AI first read (인식값). Confirmed vitals stay in
-- spo2/pulse/pi; the recognized ones never change after the reading is created.
alter table reading
    add column photo_id         bigint       unique references photo (id) on delete set null,
    add column recognized_spo2  smallint,
    add column recognized_pulse smallint,
    add column recognized_pi    numeric(4,1);
