package com.myoxylog.backup;

import java.io.InputStream;
import java.nio.file.Files;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

/**
 * 백업에서 되살리기: started with {@code --app.backup.restore-from=<file>}, the app (already migrated
 * to its schema) replaces all data with the backup and then stops. See README.
 */
@Component
class BackupRestoreRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(BackupRestoreRunner.class);

    private final BackupProperties properties;
    private final BackupArchive archive;
    private final ConfigurableApplicationContext context;

    BackupRestoreRunner(BackupProperties properties, BackupArchive archive, ConfigurableApplicationContext context) {
        this.properties = properties;
        this.archive = archive;
        this.context = context;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (properties.restoreFrom() == null) return;
        int exit;
        try (InputStream in = Files.newInputStream(properties.restoreFrom())) {
            var manifest = archive.restore(in);
            log.info("RESTORE DONE: data from the backup made at {} is back. Start the app normally now.",
                    manifest.createdAt());
            exit = 0;
        } catch (Exception e) {
            log.error("RESTORE FAILED, nothing was changed in the database: {}", e.getMessage(), e);
            exit = 1;
        }
        int code = exit;
        System.exit(SpringApplication.exit(context, () -> code));
    }
}
