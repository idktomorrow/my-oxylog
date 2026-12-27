package com.myoxylog.backup;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import tools.jackson.databind.json.JsonMapper;

/** Google sign-in (OAuth 2.0 for web server apps) and the Drive v3 REST API over plain HTTP. */
@Component
class GoogleDriveHttp implements GoogleDrive {

    private static final Logger log = LoggerFactory.getLogger(GoogleDriveHttp.class);

    /** Only files this app creates (non-sensitive), plus the account's address to show who is connected. */
    static final String SCOPES = "openid email https://www.googleapis.com/auth/drive.file";
    static final String FOLDER_NAME = "산소일기 백업";

    private static final String AUTH = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final String TOKEN = "https://oauth2.googleapis.com/token";
    private static final String REVOKE = "https://oauth2.googleapis.com/revoke";
    private static final String FILES = "https://www.googleapis.com/drive/v3/files";
    private static final String UPLOAD = "https://www.googleapis.com/upload/drive/v3/files";
    private static final String FOLDER_TYPE = "application/vnd.google-apps.folder";

    private final BackupProperties properties;
    private final JsonMapper json;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    GoogleDriveHttp(BackupProperties properties, JsonMapper json) {
        this.properties = properties;
        this.json = json;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TokenResponse(String access_token, String refresh_token, String id_token, String error) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record IdClaims(String email) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record FileJson(String id, String name, String createdTime, Boolean trashed) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record FileList(List<FileJson> files, String nextPageToken) {}

    @Override
    public String authorizationUrl(String state) {
        return AUTH + "?" + form(Map.of(
                "client_id", properties.googleClientId(),
                "redirect_uri", properties.redirectUri(),
                "response_type", "code",
                "scope", SCOPES,
                "access_type", "offline",   // a refresh token, so backups run without the admin
                "prompt", "consent",        // ask again, so Google gives a refresh token every time
                "state", state));
    }

    @Override
    public Connection connect(String code) {
        var token = token(Map.of(
                "grant_type", "authorization_code",
                "code", code,
                "client_id", properties.googleClientId(),
                "client_secret", properties.googleClientSecret(),
                "redirect_uri", properties.redirectUri()));
        if (token.refresh_token() == null) {
            throw new DriveException("Google gave no refresh token");
        }
        return new Connection(token.refresh_token(), emailIn(token.id_token()));
    }

    @Override
    public String accessToken(String refreshToken) {
        var token = token(Map.of(
                "grant_type", "refresh_token",
                "refresh_token", refreshToken,
                "client_id", properties.googleClientId(),
                "client_secret", properties.googleClientSecret()));
        return token.access_token();
    }

    @Override
    public String ensureFolder(String accessToken, String folderId) {
        if (folderId != null) {
            var response = send(get(FILES + "/" + enc(folderId) + "?fields=id,trashed", accessToken));
            if (response.statusCode() == 200 && !Boolean.TRUE.equals(read(response, FileJson.class).trashed())) {
                return folderId;
            }
            if (response.statusCode() != 404 && response.statusCode() != 200) {
                throw failure("folder check", response);
            }
        }
        var body = new LinkedHashMap<String, Object>();
        body.put("name", FOLDER_NAME);
        body.put("mimeType", FOLDER_TYPE);
        var response = send(HttpRequest.newBuilder(URI.create(FILES + "?fields=id"))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + accessToken)
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                .build());
        if (response.statusCode() != 200) throw failure("folder create", response);
        return read(response, FileJson.class).id();
    }

    @Override
    public void upload(String accessToken, String folderId, String name, Path file) {
        var metadata = new LinkedHashMap<String, Object>();
        metadata.put("name", name);
        metadata.put("parents", List.of(folderId));
        metadata.put("mimeType", "application/zip");
        // Resumable upload: one request for the metadata, then the file in one PUT.
        var start = send(HttpRequest.newBuilder(URI.create(UPLOAD + "?uploadType=resumable&fields=id"))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + accessToken)
                .header("Content-Type", "application/json; charset=UTF-8")
                .header("X-Upload-Content-Type", "application/zip")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(metadata)))
                .build());
        String session = start.headers().firstValue("Location").orElse(null);
        if (start.statusCode() != 200 || session == null) throw failure("upload start", start);
        HttpRequest put;
        try {
            put = HttpRequest.newBuilder(URI.create(session))
                    .timeout(Duration.ofMinutes(30))
                    .header("Content-Type", "application/zip")
                    .PUT(HttpRequest.BodyPublishers.ofFile(file))
                    .build();
        } catch (IOException e) {
            throw new DriveException("backup file unreadable", e);
        }
        var done = send(put);
        if (done.statusCode() != 200 && done.statusCode() != 201) throw failure("upload", done);
    }

    @Override
    public List<DriveFile> list(String accessToken, String folderId) {
        var files = new ArrayList<DriveFile>();
        String pageToken = null;
        do {
            var query = new LinkedHashMap<String, String>();
            query.put("q", "'" + folderId.replace("'", "\\'") + "' in parents and trashed = false");
            query.put("fields", "nextPageToken,files(id,name,createdTime)");
            query.put("pageSize", "1000");
            if (pageToken != null) query.put("pageToken", pageToken);
            var response = send(get(FILES + "?" + form(query), accessToken));
            if (response.statusCode() != 200) throw failure("list", response);
            var page = read(response, FileList.class);
            if (page.files() != null) {
                for (var f : page.files()) {
                    files.add(new DriveFile(f.id(), f.name(), f.createdTime() == null ? null : Instant.parse(f.createdTime())));
                }
            }
            pageToken = page.nextPageToken();
        } while (pageToken != null);
        return files;
    }

    @Override
    public void delete(String accessToken, String fileId) {
        var response = send(HttpRequest.newBuilder(URI.create(FILES + "/" + enc(fileId)))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + accessToken)
                .DELETE()
                .build());
        if (response.statusCode() != 204 && response.statusCode() != 404) throw failure("delete", response);
    }

    @Override
    public void revoke(String refreshToken) {
        try {
            send(HttpRequest.newBuilder(URI.create(REVOKE))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form(Map.of("token", refreshToken))))
                    .build());
        } catch (DriveException e) {
            log.warn("Could not revoke the Google connection: {}", e.getMessage());
        }
    }

    private TokenResponse token(Map<String, String> params) {
        var response = send(HttpRequest.newBuilder(URI.create(TOKEN))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form(params)))
                .build());
        if (response.statusCode() == 400 || response.statusCode() == 401) {
            var error = read(response, TokenResponse.class).error();
            if ("invalid_grant".equals(error)) throw new RevokedException("Google refused the grant");
            throw new DriveException("token request refused: " + error);
        }
        if (response.statusCode() != 200) throw failure("token", response);
        return read(response, TokenResponse.class);
    }

    /** The id token came straight from Google's token endpoint over HTTPS, so its claims are read as is. */
    private String emailIn(String idToken) {
        if (idToken == null) return null;
        String[] parts = idToken.split("\\.");
        if (parts.length < 2) return null;
        byte[] claims = Base64.getUrlDecoder().decode(parts[1]);
        return json.readValue(new String(claims, StandardCharsets.UTF_8), IdClaims.class).email();
    }

    private static HttpRequest get(String url, String accessToken) {
        return HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + accessToken)
                .GET()
                .build();
    }

    private HttpResponse<String> send(HttpRequest request) {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new DriveException("Google could not be reached", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DriveException("interrupted", e);
        }
    }

    private <T> T read(HttpResponse<String> response, Class<T> type) {
        return json.readValue(response.body(), type);
    }

    private static DriveException failure(String what, HttpResponse<String> response) {
        String body = response.body() == null ? "" : response.body();
        return new DriveException(what + " failed: HTTP " + response.statusCode() + " "
                + body.substring(0, Math.min(body.length(), 300)).replaceAll("\\s+", " "));
    }

    private static String form(Map<String, String> params) {
        return params.entrySet().stream()
                .map(e -> enc(e.getKey()) + "=" + enc(e.getValue()))
                .collect(Collectors.joining("&"));
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
