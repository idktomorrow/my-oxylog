package com.myoxylog.admin;

import java.time.Clock;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.myoxylog.account.AccountRepository;
import com.myoxylog.admin.AdminErrors.AdminRequestException;
import com.myoxylog.auth.CurrentUser;
import com.myoxylog.auth.PasswordReset;

/** Admin-only account management (ADR-0004). Access to /api/admin/** is limited to admins in SecurityConfig. */
@RestController
class AdminAccountController {

    static final int MIN_PASSWORD_LENGTH = 8;

    private final AccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final PasswordReset passwordReset;
    private final Clock clock;

    AdminAccountController(AccountRepository accounts, PasswordEncoder passwordEncoder,
                           PasswordReset passwordReset, Clock clock) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.passwordReset = passwordReset;
        this.clock = clock;
    }

    record NewAccount(String username, String password) {}

    record ManagedAccount(long id, String username) {}

    record NewPassword(String password) {}

    static final String NO_SUCH_ACCOUNT = "내가 만든 계정 중에 그런 계정이 없어요.";

    /** The accounts this admin created. */
    @GetMapping("/api/admin/accounts")
    List<ManagedAccount> list(@AuthenticationPrincipal CurrentUser admin) {
        return accounts.findManagedBy(admin.accountId()).stream()
                .map(a -> new ManagedAccount(a.id(), a.username()))
                .toList();
    }

    @PostMapping("/api/admin/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    ManagedAccount create(@AuthenticationPrincipal CurrentUser admin, @RequestBody NewAccount body) {
        String username = body.username() == null ? "" : body.username().trim();
        if (username.isEmpty()) {
            throw new AdminRequestException(HttpStatus.BAD_REQUEST, "아이디를 입력해 주세요.");
        }
        String hash = passwordEncoder.encode(checkedPassword(body.password()));
        return accounts.insertManaged(username, hash, admin.accountId(), clock.instant())
                .map(a -> new ManagedAccount(a.id(), a.username()))
                .orElseThrow(() -> new AdminRequestException(HttpStatus.CONFLICT, "이미 있는 아이디예요. 다른 아이디를 써 주세요."));
    }

    /** Sets a new password for an account this admin created; the account is logged out everywhere. */
    @PostMapping("/api/admin/accounts/{id}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resetPassword(@AuthenticationPrincipal CurrentUser admin, @PathVariable long id, @RequestBody NewPassword body) {
        var account = accounts.findManaged(admin.accountId(), id)
                .orElseThrow(() -> new AdminRequestException(HttpStatus.NOT_FOUND, NO_SUCH_ACCOUNT));
        passwordReset.reset(account, checkedPassword(body.password()));
    }

    private static String checkedPassword(String password) {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new AdminRequestException(HttpStatus.BAD_REQUEST,
                    "비밀번호는 " + MIN_PASSWORD_LENGTH + "글자 이상으로 정해 주세요.");
        }
        return password;
    }
}
