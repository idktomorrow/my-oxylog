package com.myoxylog.demo;

import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import com.myoxylog.auth.LoginSessions;
import com.myoxylog.auth.SessionCookies;

@RestController
class DemoController {

    private final DemoProperties properties;
    private final DemoAccount demoAccount;
    private final LoginSessions sessions;
    private final SessionCookies cookies;

    DemoController(DemoProperties properties, DemoAccount demoAccount, LoginSessions sessions, SessionCookies cookies) {
        this.properties = properties;
        this.demoAccount = demoAccount;
        this.sessions = sessions;
        this.cookies = cookies;
    }

    record DemoStatus(boolean enabled) {}

    /** Public: lets the login screen decide whether to show the "체험해 보기" button. */
    @GetMapping("/api/demo")
    DemoStatus status() {
        return new DemoStatus(properties.enabled());
    }

    /** Public: logs straight into the shared demo account, no password. 404 when the demo is off. */
    @PostMapping("/api/demo/login")
    ResponseEntity<Void> login(HttpServletResponse response) {
        if (!properties.enabled()) {
            return ResponseEntity.notFound().build();
        }
        cookies.write(response, sessions.start(demoAccount.ensure()));
        return ResponseEntity.noContent().build();
    }

    /** Admin only (/api/admin/**): puts the demo data back to how it starts. */
    @PostMapping("/api/admin/demo/reset")
    ResponseEntity<Void> reset() {
        if (!properties.enabled()) {
            return ResponseEntity.notFound().build();
        }
        demoAccount.reset();
        return ResponseEntity.noContent().build();
    }
}
