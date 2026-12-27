package com.myoxylog.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.myoxylog.backup.GoogleDrive;

/** Google Drive in memory: uploads are kept as bytes. All values are synthetic. */
public class FakeGoogleDrive implements GoogleDrive {

    public static final String EMAIL = "synthetic-admin@example.com";

    public record Stored(String id, String folderId, String name, byte[] bytes) {}

    private final Map<String, Stored> files = new LinkedHashMap<>();
    private final List<String> folders = new ArrayList<>();
    private final List<String> revoked = new ArrayList<>();
    private boolean refuseToken;
    private boolean failUpload;
    private int nextId;

    public synchronized void reset() {
        files.clear();
        folders.clear();
        revoked.clear();
        refuseToken = false;
        failUpload = false;
        nextId = 0;
    }

    public synchronized void refuseTokens() {
        refuseToken = true;
    }

    public synchronized void failUploads() {
        failUpload = true;
    }

    public synchronized List<Stored> files() {
        return List.copyOf(files.values());
    }

    public synchronized List<String> revoked() {
        return List.copyOf(revoked);
    }

    /** A file already in the backup folder, as if an earlier backup had made it. */
    public synchronized void put(String folderId, String name) {
        String id = "file-" + (++nextId);
        files.put(id, new Stored(id, folderId, name, new byte[0]));
    }

    public synchronized String folder() {
        return folders.isEmpty() ? null : folders.getLast();
    }

    @Override
    public String authorizationUrl(String state) {
        return "https://accounts.example/auth?state=" + state;
    }

    @Override
    public synchronized Connection connect(String code) {
        if (code.equals("refused")) throw new DriveException("refused");
        return new Connection("refresh-" + code, EMAIL);
    }

    @Override
    public synchronized String accessToken(String refreshToken) {
        if (refuseToken) throw new RevokedException("refused");
        return "access-" + refreshToken;
    }

    @Override
    public synchronized String ensureFolder(String accessToken, String folderId) {
        if (folderId != null && folders.contains(folderId)) return folderId;
        String id = "folder-" + (++nextId);
        folders.add(id);
        return id;
    }

    @Override
    public synchronized void upload(String accessToken, String folderId, String name, Path file) {
        if (failUpload) throw new DriveException("upload failed: HTTP 500");
        try {
            String id = "file-" + (++nextId);
            files.put(id, new Stored(id, folderId, name, Files.readAllBytes(file)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public synchronized List<DriveFile> list(String accessToken, String folderId) {
        return files.values().stream()
                .filter(f -> f.folderId().equals(folderId))
                .map(f -> new DriveFile(f.id(), f.name(), Instant.EPOCH))
                .toList();
    }

    @Override
    public synchronized void delete(String accessToken, String fileId) {
        files.remove(fileId);
    }

    @Override
    public synchronized void revoke(String refreshToken) {
        revoked.add(refreshToken);
    }
}
