package com.myoxylog.backup;

import java.io.FilterInputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import javax.sql.DataSource;

import org.postgresql.PGConnection;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import tools.jackson.databind.json.JsonMapper;

/**
 * One backup file: a zip with {@code manifest.json}, every table as CSV ({@code db/<table>.csv},
 * written with PostgreSQL's COPY from one consistent snapshot) and every photo file
 * ({@code photos/...}). Restoring needs the same schema version (the app migrates first).
 * The backup settings themselves (with the Google token) are left out.
 */
@Component
class BackupArchive {

    static final int FORMAT = 1;
    static final Set<String> LEFT_OUT = Set.of("flyway_schema_history", "backup_setting", "backup_oauth_state");

    private final DataSource dataSource;
    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final Clock clock;
    private final Path photoDir;

    BackupArchive(DataSource dataSource, JdbcClient jdbc, JsonMapper json, Clock clock,
                  @Value("${app.photo.dir}") Path photoDir) {
        this.dataSource = dataSource;
        this.jdbc = jdbc;
        this.json = json;
        this.clock = clock;
        this.photoDir = photoDir.toAbsolutePath().normalize();
    }

    record Manifest(int format, String schemaVersion, Instant createdAt, List<String> tables) {}

    /** The backup file does not match this app (another version, or not a backup at all). */
    static class IncompatibleBackupException extends RuntimeException {
        IncompatibleBackupException(String message) {
            super(message);
        }
    }

    void write(OutputStream out) {
        List<String> tables = tablesInRestoreOrder();
        try (var zip = new ZipOutputStream(out, StandardCharsets.UTF_8);
             Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ); // one snapshot
            connection.setReadOnly(true);
            try {
                zip.putNextEntry(new ZipEntry("manifest.json"));
                zip.write(json.writeValueAsBytes(new Manifest(FORMAT, schemaVersion(), clock.instant(), tables)));
                zip.closeEntry();
                var copy = connection.unwrap(PGConnection.class).getCopyAPI();
                for (String table : tables) {
                    zip.putNextEntry(new ZipEntry("db/" + table + ".csv"));
                    copy.copyOut("COPY (SELECT * FROM " + quote(table) + orderFor(table)
                            + ") TO STDOUT WITH (FORMAT csv, HEADER true)", new KeepOpen(zip));
                    zip.closeEntry();
                }
            } finally {
                connection.rollback();
                connection.setReadOnly(false);
                connection.setAutoCommit(true);
            }
            writePhotos(zip);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (SQLException e) {
            throw new IllegalStateException("backup could not read the database", e);
        }
    }

    /**
     * Replaces everything in the database (except the backup settings) and the photo folder with
     * the backup's contents. The database part is one transaction: on any error nothing changes.
     */
    Manifest restore(InputStream in) {
        Path stagedPhotos = null;
        try (var zip = new ZipInputStream(in, StandardCharsets.UTF_8);
             Connection connection = dataSource.getConnection()) {
            ZipEntry entry = zip.getNextEntry();
            if (entry == null || !entry.getName().equals("manifest.json")) {
                throw new IncompatibleBackupException("not a backup file");
            }
            Manifest manifest = json.readValue(zip.readAllBytes(), Manifest.class);
            check(manifest);

            connection.setAutoCommit(false);
            try {
                var copy = connection.unwrap(PGConnection.class).getCopyAPI();
                try (var statement = connection.createStatement()) {
                    statement.execute("TRUNCATE " + String.join(", ", manifest.tables().stream().map(BackupArchive::quote).toList())
                            + " RESTART IDENTITY CASCADE");
                }
                var restored = new HashSet<String>();
                stagedPhotos = Files.createTempDirectory(photoDir.getParent() == null ? Path.of(".") : photoDir.getParent(),
                        ".restore-photos-");
                while ((entry = zip.getNextEntry()) != null) {
                    String name = entry.getName();
                    if (name.startsWith("db/") && name.endsWith(".csv")) {
                        String table = name.substring(3, name.length() - 4);
                        if (!manifest.tables().contains(table) || !restored.add(table)) {
                            throw new IncompatibleBackupException("unexpected table " + table);
                        }
                        copy.copyIn("COPY " + quote(table) + " FROM STDIN WITH (FORMAT csv, HEADER match)", new KeepOpenIn(zip));
                    } else if (name.startsWith("photos/") && !entry.isDirectory()) {
                        Path target = stagedPhotos.resolve(name.substring("photos/".length())).normalize();
                        if (!target.startsWith(stagedPhotos)) throw new IncompatibleBackupException("bad photo path");
                        Files.createDirectories(target.getParent());
                        Files.copy(zip, target);
                    }
                }
                if (!restored.containsAll(manifest.tables())) {
                    throw new IncompatibleBackupException("tables missing from the backup");
                }
                resetSequences(connection);
                connection.commit();
            } catch (Exception e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
            replacePhotos(stagedPhotos);
            return manifest;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (SQLException e) {
            throw new IllegalStateException("backup could not be restored into the database", e);
        } finally {
            if (stagedPhotos != null) deleteTree(stagedPhotos);
        }
    }

    private void check(Manifest manifest) {
        if (manifest.format() != FORMAT) {
            throw new IncompatibleBackupException("backup format " + manifest.format() + " is not " + FORMAT);
        }
        if (!schemaVersion().equals(manifest.schemaVersion())) {
            throw new IncompatibleBackupException("backup is of schema version " + manifest.schemaVersion()
                    + " but the database is at " + schemaVersion() + "; run the app version that made it");
        }
        if (!new TreeSet<>(manifest.tables()).equals(new TreeSet<>(tablesInRestoreOrder()))) {
            throw new IncompatibleBackupException("backup tables do not match the database");
        }
    }

    String schemaVersion() {
        return jdbc.sql("""
                select version from flyway_schema_history
                where success and version is not null
                order by installed_rank desc limit 1
                """).query(String.class).single();
    }

    /** Tables in an order where every table comes after the tables it refers to. */
    List<String> tablesInRestoreOrder() {
        List<String> tables = jdbc.sql("select tablename from pg_tables where schemaname = 'public' order by tablename")
                .query(String.class).list().stream()
                .filter(t -> !LEFT_OUT.contains(t))
                .toList();
        Map<String, Set<String>> parents = new HashMap<>();
        jdbc.sql("""
                select c.conrelid::regclass::text as child, c.confrelid::regclass::text as parent
                from pg_constraint c
                where c.contype = 'f' and c.connamespace = 'public'::regnamespace and c.conrelid <> c.confrelid
                """).query((rs, n) -> Map.entry(rs.getString("child"), rs.getString("parent")))
                .list()
                .forEach(e -> parents.computeIfAbsent(e.getKey(), k -> new HashSet<>()).add(e.getValue()));
        var ordered = new ArrayList<String>();
        var remaining = new ArrayList<>(tables);
        while (!remaining.isEmpty()) {
            String next = remaining.stream()
                    .filter(t -> ordered.containsAll(parents.getOrDefault(t, Set.of()).stream().filter(tables::contains).toList()))
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("tables refer to each other in a loop: " + remaining));
            ordered.add(next);
            remaining.remove(next);
        }
        return ordered;
    }

    /** Rows that refer to rows of the same table (account.created_by) must come after them: id order. */
    private String orderFor(String table) {
        boolean hasId = jdbc.sql("""
                select count(*) from information_schema.columns
                where table_schema = 'public' and table_name = ? and column_name = 'id'
                """).param(table).query(Integer.class).single() > 0;
        return hasId ? " ORDER BY id" : "";
    }

    private static void resetSequences(Connection connection) throws SQLException {
        var sequences = new ArrayList<String[]>();
        try (var statement = connection.createStatement();
             var rs = statement.executeQuery("""
                     select table_name, column_name, seq from (
                         select table_name, column_name,
                                pg_get_serial_sequence(quote_ident(table_schema) || '.' || quote_ident(table_name), column_name) as seq
                         from information_schema.columns
                         where table_schema = 'public'
                     ) c
                     where seq is not null
                     """)) {
            while (rs.next()) sequences.add(new String[] {rs.getString(1), rs.getString(2), rs.getString(3)});
        }
        for (String[] s : sequences) {
            try (var statement = connection.prepareStatement(
                    "select setval(?, coalesce((select max(" + quote(s[1]) + ") from " + quote(s[0]) + "), 0) + 1, false)")) {
                statement.setString(1, s[2]);
                statement.execute();
            }
        }
    }

    private void writePhotos(ZipOutputStream zip) throws IOException {
        if (!Files.isDirectory(photoDir)) return;
        List<Path> files;
        try (Stream<Path> walk = Files.walk(photoDir)) {
            files = walk.filter(Files::isRegularFile).sorted().toList();
        }
        for (Path file : files) {
            String relative = photoDir.relativize(file).toString().replace('\\', '/');
            zip.putNextEntry(new ZipEntry("photos/" + relative));
            Files.copy(file, zip);
            zip.closeEntry();
        }
    }

    private void replacePhotos(Path staged) throws IOException {
        Files.createDirectories(photoDir);
        try (Stream<Path> old = Files.list(photoDir)) {
            for (Path p : old.toList()) deleteTree(p);
        }
        List<Path> files;
        try (Stream<Path> walk = Files.walk(staged)) {
            files = walk.filter(Files::isRegularFile).toList();
        }
        for (Path file : files) {
            Path target = photoDir.resolve(staged.relativize(file).toString());
            Files.createDirectories(target.getParent());
            Files.move(file, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void deleteTree(Path root) {
        if (!Files.exists(root)) return;
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String quote(String identifier) {
        return '"' + identifier.replace("\"", "\"\"") + '"';
    }

    /** COPY closes nothing it is given, but keep the zip open regardless. */
    private static final class KeepOpen extends FilterOutputStream {
        KeepOpen(OutputStream out) {
            super(out);
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            out.write(b, off, len);
        }

        @Override
        public void close() throws IOException {
            flush();
        }
    }

    private static final class KeepOpenIn extends FilterInputStream {
        KeepOpenIn(InputStream in) {
            super(in);
        }

        @Override
        public void close() {}
    }
}
