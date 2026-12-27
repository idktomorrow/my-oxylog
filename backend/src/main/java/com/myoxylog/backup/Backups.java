package com.myoxylog.backup;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Comparator;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import jakarta.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.myoxylog.config.ClockConfig;

/**
 * 자동 백업: once a day (03:00 Korean time, or at the next hourly check if that was missed because
 * the computer was off) the whole app goes into one file in the admin's Google Drive.
 */
@Service
class Backups {

    private static final Logger log = LoggerFactory.getLogger(Backups.class);

    static final String FILE_PREFIX = "산소일기-백업-";
    static final String REVOKED = "구글 드라이브 연결이 끊겼어요. 다시 연결해 주세요.";
    static final String FAILED = "백업을 올리지 못했어요. 한 시간 뒤에 다시 해 볼게요.";

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final BackupRepository settings;
    private final BackupArchive archive;
    private final GoogleDrive drive;
    private final BackupProperties properties;
    private final Clock clock;
    private final AtomicBoolean running = new AtomicBoolean();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(Thread.ofVirtual().name("backup").factory());

    Backups(BackupRepository settings, BackupArchive archive, GoogleDrive drive, BackupProperties properties, Clock clock) {
        this.settings = settings;
        this.archive = archive;
        this.drive = drive;
        this.properties = properties;
        this.clock = clock;
    }

    boolean running() {
        return running.get();
    }

    String startConnect() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String state = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        settings.saveState(state, clock.instant());
        return drive.authorizationUrl(state);
    }

    /** Google's answer to the sign-in; false when it was refused, expired or not ours. */
    boolean finishConnect(String state, String code) {
        if (state == null || !settings.takeState(state, clock.instant()) || code == null) return false;
        try {
            var connection = drive.connect(code);
            String previous = settings.get().googleRefreshToken();
            settings.connect(connection.refreshToken(), connection.email());
            if (previous != null && !previous.equals(connection.refreshToken())) drive.revoke(previous);
            return true;
        } catch (RuntimeException e) {
            log.warn("Google connection failed: {}", e.getMessage());
            return false;
        }
    }

    void disconnect() {
        String token = settings.get().googleRefreshToken();
        settings.disconnect(null);
        if (token != null) drive.revoke(token);
    }

    /** Hourly: back up when the day's backup is due and the last try was not just now. */
    @Scheduled(cron = "0 0 * * * *", zone = "Asia/Seoul")
    void runIfDue() {
        var s = settings.get();
        if (!s.enabled() || !s.connected()) return;
        Instant now = clock.instant();
        if (s.lastAttemptAt() != null && s.lastAttemptAt().isAfter(now.minus(Duration.ofMinutes(50)))) return;
        boolean threeAm = now.atZone(ClockConfig.KOREA).getHour() == 3;
        boolean due = s.lastSuccessAt() == null
                || s.lastSuccessAt().isBefore(now.minus(Duration.ofHours(25)))
                || threeAm && s.lastSuccessAt().isBefore(now.minus(Duration.ofHours(12)));
        if (due) start();
    }

    /** Starts a backup in the background; false if one is already running. */
    boolean start() {
        if (!running.compareAndSet(false, true)) return false;
        try {
            worker.execute(() -> {
                try {
                    backupOnce();
                } finally {
                    running.set(false);
                }
            });
        } catch (RuntimeException e) {
            running.set(false);
            throw e;
        }
        return true;
    }

    private void backupOnce() {
        var s = settings.get();
        if (!s.connected()) return;
        Instant now = clock.instant();
        settings.attempted(now);
        String name = FILE_PREFIX + STAMP.format(now.atZone(ClockConfig.KOREA)) + ".zip";
        Path file = null;
        try {
            file = Files.createTempFile("oxylog-backup-", ".zip");
            try (OutputStream out = Files.newOutputStream(file)) {
                archive.write(out);
            }
            String token = drive.accessToken(s.googleRefreshToken());
            String folder = drive.ensureFolder(token, s.driveFolderId());
            drive.upload(token, folder, name, file);
            settings.succeeded(clock.instant(), name, folder);
            prune(token, folder);
            log.info("Backup {} uploaded ({} bytes)", name, Files.size(file));
        } catch (GoogleDrive.RevokedException e) {
            log.warn("Backup stopped: the Google connection was taken back");
            settings.disconnect(REVOKED);
        } catch (Exception e) {
            log.warn("Backup failed: {}", e.toString());
            settings.failed(FAILED);
        } finally {
            if (file != null) {
                try {
                    Files.deleteIfExists(file);
                } catch (Exception e) {
                    log.warn("Could not delete the temporary backup file {}", file);
                }
            }
        }
    }

    /** Keeps the newest backups; only files this app made in its own folder are ever looked at. */
    private void prune(String token, String folder) {
        try {
            var old = drive.list(token, folder).stream()
                    .filter(f -> f.name() != null && f.name().startsWith(FILE_PREFIX) && f.name().endsWith(".zip"))
                    .sorted(Comparator.comparing(GoogleDrive.DriveFile::name).reversed())
                    .skip(properties.keep())
                    .toList();
            for (var f : old) drive.delete(token, f.id());
        } catch (RuntimeException e) {
            log.warn("Could not remove old backups: {}", e.getMessage());
        }
    }

    @PreDestroy
    void stop() {
        worker.shutdownNow();
    }
}
