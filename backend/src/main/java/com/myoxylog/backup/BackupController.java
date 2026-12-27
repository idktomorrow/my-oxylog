package com.myoxylog.backup;

import java.net.URI;
import java.time.Instant;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 자동 백업 on the admin screen, and the address Google sends the admin back to after signing in. */
@RestController
class BackupController {

    static final String NOT_SET_UP = "구글 연결 준비가 아직 안 됐어요. 설명서대로 구글 설정을 먼저 해 주세요.";
    static final String CONNECT_FIRST = "먼저 구글 드라이브를 연결해 주세요.";

    private final Backups backups;
    private final BackupRepository settings;
    private final BackupProperties properties;

    BackupController(Backups backups, BackupRepository settings, BackupProperties properties) {
        this.backups = backups;
        this.settings = settings;
        this.properties = properties;
    }

    /**
     * @param connectAt the address (on this computer) where "구글 드라이브 연결" works, because only
     *                  that address is registered with Google
     */
    record Status(boolean googleReady, String connectAt, boolean connected, String googleEmail, boolean enabled,
                  boolean running, Instant lastSuccessAt, String lastFileName, String lastError, int keep) {}

    record Enabled(Boolean enabled) {}

    record Link(String url) {}

    record Message(String message) {}

    @GetMapping("/api/admin/backup")
    Status status() {
        var s = settings.get();
        URI redirect = URI.create(properties.redirectUri());
        String connectAt = redirect.getScheme() + "://" + redirect.getAuthority();
        return new Status(properties.googleConfigured(), connectAt, s.connected(), s.googleEmail(), s.enabled(),
                backups.running(), s.lastSuccessAt(), s.lastFileName(), s.lastError(), properties.keep());
    }

    @PutMapping("/api/admin/backup")
    ResponseEntity<?> setEnabled(@RequestBody Enabled body) {
        if (body.enabled() == null) return ResponseEntity.badRequest().body(new Message("입력한 내용을 다시 확인해 주세요."));
        if (body.enabled() && !settings.get().connected()) {
            return ResponseEntity.badRequest().body(new Message(CONNECT_FIRST));
        }
        settings.setEnabled(body.enabled());
        if (body.enabled() && settings.get().lastSuccessAt() == null) backups.start(); // first one right away
        return ResponseEntity.ok(status());
    }

    @PostMapping("/api/admin/backup/google")
    ResponseEntity<?> connect() {
        if (!properties.googleConfigured()) return ResponseEntity.badRequest().body(new Message(NOT_SET_UP));
        return ResponseEntity.ok(new Link(backups.startConnect()));
    }

    @DeleteMapping("/api/admin/backup/google")
    Status disconnect() {
        backups.disconnect();
        return status();
    }

    @PostMapping("/api/admin/backup/run")
    ResponseEntity<?> runNow() {
        if (!settings.get().connected()) return ResponseEntity.badRequest().body(new Message(CONNECT_FIRST));
        backups.start();
        return ResponseEntity.accepted().body(status());
    }

    /** Google sends the browser here; the one-time state proves the admin asked for it a moment ago. */
    @GetMapping("/api/backup/google/callback")
    ResponseEntity<Void> callback(@RequestParam(required = false) String state,
                                  @RequestParam(required = false) String code) {
        boolean ok = backups.finishConnect(state, code);
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create("/?backup=" + (ok ? "connected" : "failed")))
                .build();
    }
}
