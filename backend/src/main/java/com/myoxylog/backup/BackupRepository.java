package com.myoxylog.backup;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The one row of backup settings, and the one-time states of the Google sign-in. */
@Repository
class BackupRepository {

    private final JdbcClient jdbc;

    BackupRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    record Setting(boolean enabled, String googleRefreshToken, String googleEmail, String driveFolderId,
                   Instant lastAttemptAt, Instant lastSuccessAt, String lastFileName, String lastError) {

        boolean connected() {
            return googleRefreshToken != null;
        }
    }

    Setting get() {
        ensureRow();
        return jdbc.sql("""
                select enabled, google_refresh_token, google_email, drive_folder_id,
                       last_attempt_at, last_success_at, last_file_name, last_error
                from backup_setting where id = 1
                """).query(Setting.class).single();
    }

    void connect(String refreshToken, String email) {
        ensureRow();
        jdbc.sql("update backup_setting set google_refresh_token = ?, google_email = ?, last_error = null where id = 1")
                .params(refreshToken, email).update();
    }

    /** Forgets the Google connection and turns backups off. The record of the last backup stays. */
    void disconnect(String error) {
        ensureRow();
        jdbc.sql("""
                update backup_setting
                set enabled = false, google_refresh_token = null, google_email = null, drive_folder_id = null,
                    last_error = ?
                where id = 1
                """).param(error).update();
    }

    void setEnabled(boolean enabled) {
        ensureRow();
        jdbc.sql("update backup_setting set enabled = ? where id = 1").param(enabled).update();
    }

    void attempted(Instant at) {
        jdbc.sql("update backup_setting set last_attempt_at = ? where id = 1").param(Timestamp.from(at)).update();
    }

    void succeeded(Instant at, String fileName, String folderId) {
        jdbc.sql("""
                update backup_setting
                set last_success_at = ?, last_file_name = ?, drive_folder_id = ?, last_error = null
                where id = 1
                """).params(Timestamp.from(at), fileName, folderId).update();
    }

    void failed(String error) {
        jdbc.sql("update backup_setting set last_error = ? where id = 1").param(error).update();
    }

    void saveState(String state, Instant now) {
        jdbc.sql("delete from backup_oauth_state where created_at < ?").param(Timestamp.from(now.minusSeconds(3600))).update();
        jdbc.sql("insert into backup_oauth_state (state, created_at) values (?, ?)")
                .params(state, Timestamp.from(now)).update();
    }

    /** Uses up a state; true only once, and only within ten minutes of the press. */
    boolean takeState(String state, Instant now) {
        Optional<Timestamp> created = jdbc.sql("delete from backup_oauth_state where state = ? returning created_at")
                .param(state).query(Timestamp.class).optional();
        return created.isPresent() && created.get().toInstant().isAfter(now.minusSeconds(600));
    }

    private void ensureRow() {
        jdbc.sql("insert into backup_setting (id) values (1) on conflict do nothing").update();
    }
}
