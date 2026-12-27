-- 자동 백업 (automatic backup to Google Drive), set up on the admin screen. One row (id = 1).
create table backup_setting (
    id                    int          primary key check (id = 1),
    enabled               boolean      not null default false,
    google_refresh_token  text,
    google_email          text,
    drive_folder_id       text,
    last_attempt_at       timestamptz,
    last_success_at       timestamptz,
    last_file_name        text,
    last_error            text
);

-- One-time codes that tie Google's answer to the "구글 드라이브 연결" press that asked for it.
create table backup_oauth_state (
    state       text         primary key,
    created_at  timestamptz  not null
);
