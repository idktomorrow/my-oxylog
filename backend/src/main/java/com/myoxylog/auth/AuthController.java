package com.myoxylog.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.myoxylog.account.AccountRepository;
import com.myoxylog.account.Role;

@RestController
class AuthController {

    static final String WRONG_CREDENTIALS = "아이디나 비밀번호가 맞지 않아요. 다시 확인해 주세요.";
    /** Longer input is never a real login; it is refused before anything is looked up or stored. */
    static final int MAX_USERNAME_LENGTH = 64;
    static final int MAX_PASSWORD_LENGTH = 200;

    private final AccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final LoginSessions sessions;
    private final SessionCookies cookies;
    private final LoginLockout lockout;
    /** Checked against when the username does not exist, so that answer takes as long as a wrong password. */
    private final String dummyPasswordHash;

    AuthController(AccountRepository accounts, PasswordEncoder passwordEncoder,
                   LoginSessions sessions, SessionCookies cookies, LoginLockout lockout) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.sessions = sessions;
        this.cookies = cookies;
        this.lockout = lockout;
        this.dummyPasswordHash = passwordEncoder.encode("no-account-has-this-password");
    }

    record LoginRequest(String username, String password) {}

    record ErrorResponse(String message) {}

    record MeResponse(String username, Role role, boolean demo) {}

    @PostMapping("/api/login")
    ResponseEntity<?> login(@RequestBody LoginRequest request, HttpServletResponse response) {
        String username = request.username() == null ? "" : request.username().trim();
        if (username.length() > MAX_USERNAME_LENGTH
                || (request.password() != null && request.password().length() > MAX_PASSWORD_LENGTH)) {
            return wrongCredentials();
        }
        var lockedUntil = lockout.lockedUntil(username);
        if (lockedUntil.isPresent()) {
            return locked(lockedUntil.get());
        }
        String password = request.password() == null ? "" : request.password();
        var found = accounts.findByUsername(username);
        // Always check one password, even for an unknown username, so timing does not tell which exist.
        boolean matches = passwordEncoder.matches(password, found.map(a -> a.passwordHash()).orElse(dummyPasswordHash));
        var account = found.filter(a -> matches && request.password() != null);
        if (account.isEmpty()) {
            return lockout.recordFailure(username)
                    .map(this::locked)
                    .orElseGet(AuthController::wrongCredentials);
        }
        lockout.recordSuccess(username);
        cookies.write(response, sessions.start(account.get().id()));
        return ResponseEntity.noContent().build();
    }

    private static ResponseEntity<ErrorResponse> wrongCredentials() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ErrorResponse(WRONG_CREDENTIALS));
    }

    private ResponseEntity<ErrorResponse> locked(java.time.Instant until) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(new ErrorResponse(lockout.lockedMessage(until)));
    }

    @PostMapping("/api/logout")
    ResponseEntity<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        cookies.read(request).ifPresent(sessions::end);
        cookies.clear(response);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/me")
    MeResponse me(@AuthenticationPrincipal CurrentUser user) {
        return new MeResponse(user.username(), user.role(), user.demo());
    }
}
