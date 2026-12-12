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

    private final AccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final LoginSessions sessions;
    private final SessionCookies cookies;

    AuthController(AccountRepository accounts, PasswordEncoder passwordEncoder,
                   LoginSessions sessions, SessionCookies cookies) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.sessions = sessions;
        this.cookies = cookies;
    }

    record LoginRequest(String username, String password) {}

    record ErrorResponse(String message) {}

    record MeResponse(String username, Role role) {}

    @PostMapping("/api/login")
    ResponseEntity<?> login(@RequestBody LoginRequest request, HttpServletResponse response) {
        var account = accounts.findByUsername(request.username() == null ? "" : request.username().trim())
                .filter(a -> request.password() != null && passwordEncoder.matches(request.password(), a.passwordHash()));
        if (account.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ErrorResponse(WRONG_CREDENTIALS));
        }
        cookies.write(response, sessions.start(account.get().id()));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/logout")
    ResponseEntity<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        cookies.read(request).ifPresent(sessions::end);
        cookies.clear(response);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/me")
    MeResponse me(@AuthenticationPrincipal CurrentUser user) {
        return new MeResponse(user.username(), user.role());
    }
}
