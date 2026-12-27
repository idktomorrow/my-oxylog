package com.myoxylog.backup;

import java.nio.file.Path;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 자동 백업 settings.
 *
 * @param googleClientId     OAuth client of the Google Cloud project the admin made (blank = not set up)
 * @param googleClientSecret its secret (untracked .env only)
 * @param redirectUri        where Google sends the admin back; must be registered on that client.
 *                           A fixed address on this computer, because the public address changes.
 * @param keep               how many backup files to keep in the Drive folder; older ones are removed
 * @param restoreFrom        a backup file to restore on start, after which the app stops (see README)
 */
@ConfigurationProperties("app.backup")
record BackupProperties(
        @DefaultValue("") String googleClientId,
        @DefaultValue("") String googleClientSecret,
        @DefaultValue("http://localhost:8080/api/backup/google/callback") String redirectUri,
        @DefaultValue("14") int keep,
        Path restoreFrom) {

    boolean googleConfigured() {
        return !googleClientId.isBlank() && !googleClientSecret.isBlank();
    }
}
