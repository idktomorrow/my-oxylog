package com.myoxylog.backup;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

/** The parts of Google sign-in and Google Drive that backups use. Only files this app made are visible. */
public interface GoogleDrive {

    /** The Google page where the admin signs in and allows access; it comes back with {@code state}. */
    String authorizationUrl(String state);

    /** Trades the one-time code from Google's answer for a long-lived refresh token. */
    Connection connect(String code);

    /** A short-lived access token. Throws {@link RevokedException} when the connection was taken back. */
    String accessToken(String refreshToken);

    /** The backup folder: {@code folderId} if it still exists and is not in the trash, else a new one. */
    String ensureFolder(String accessToken, String folderId);

    void upload(String accessToken, String folderId, String name, Path file);

    List<DriveFile> list(String accessToken, String folderId);

    void delete(String accessToken, String fileId);

    /** Best effort: tells Google this app no longer needs access. */
    void revoke(String refreshToken);

    record Connection(String refreshToken, String email) {}

    record DriveFile(String id, String name, Instant createdTime) {}

    /** Google no longer accepts the refresh token (access removed, password changed, ...). */
    class RevokedException extends RuntimeException {
        public RevokedException(String message) {
            super(message);
        }
    }

    /** Google answered with an error, or could not be reached. */
    class DriveException extends RuntimeException {
        public DriveException(String message) {
            super(message);
        }

        DriveException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
