package com.myoxylog.demo;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import com.myoxylog.auth.CurrentUser;
import com.myoxylog.auth.LoginSessions;
import com.myoxylog.auth.SessionCookies;

@RestController
class DemoController {

    private final DemoProperties properties;
    private final DemoAccount demoAccount;
    private final LoginSessions sessions;
    private final SessionCookies cookies;
    private final DemoLoginLimiter limiter;

    DemoController(DemoProperties properties, DemoAccount demoAccount, LoginSessions sessions, SessionCookies cookies,
                   DemoLoginLimiter limiter) {
        this.properties = properties;
        this.demoAccount = demoAccount;
        this.sessions = sessions;
        this.cookies = cookies;
        this.limiter = limiter;
    }

    record DemoStatus(boolean enabled) {}

    record ErrorResponse(String message) {}

    /** Public: lets the login screen decide whether to show the "체험해 보기" button. */
    @GetMapping("/api/demo")
    DemoStatus status() {
        return new DemoStatus(properties.enabled());
    }

    /**
     * Public: logs straight into the shared demo account, no password. 404 when the demo is off.
     * Someone already logged into a real account stays in it (409), and a browser already in the demo
     * keeps its session. One client address may press it {@code app.demo.logins-per-ip-per-hour}
     * times an hour (429 after that), and only the most recently used demo logins are kept.
     */
    @PostMapping("/api/demo/login")
    ResponseEntity<?> login(@AuthenticationPrincipal CurrentUser user, HttpServletRequest request,
                            HttpServletResponse response) {
        if (!properties.enabled()) {
            return ResponseEntity.notFound().build();
        }
        if (user != null) {
            return user.demo()
                    ? ResponseEntity.noContent().build()
                    : ResponseEntity.status(HttpStatus.CONFLICT)
                            .body(new ErrorResponse("이미 로그인되어 있어요. 체험하려면 먼저 로그아웃해 주세요."));
        }
        if (!limiter.tryPress(request.getRemoteAddr())) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(new ErrorResponse("체험하기를 너무 여러 번 눌렀어요. 잠시 뒤 다시 해 주세요."));
        }
        long demoId = demoAccount.ensure();
        cookies.write(response, sessions.start(demoId));
        sessions.keepMostRecent(demoId, properties.maxSessions());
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
