package com.myoxylog.auth;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.myoxylog.account.Account;
import com.myoxylog.account.AccountRepository;

/**
 * Sets a new password chosen by an admin. Every existing login of the account ends (a lost or
 * borrowed phone stops working) and a login lockout is lifted so the new password works at once.
 */
@Component
public class PasswordReset {

    private final AccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final LoginSessions sessions;
    private final LoginLockout lockout;

    PasswordReset(AccountRepository accounts, PasswordEncoder passwordEncoder,
                  LoginSessions sessions, LoginLockout lockout) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.sessions = sessions;
        this.lockout = lockout;
    }

    @Transactional
    public void reset(Account account, String newPassword) {
        accounts.updatePasswordHash(account.id(), passwordEncoder.encode(newPassword));
        sessions.endAll(account.id());
        lockout.recordSuccess(account.username());
    }
}
