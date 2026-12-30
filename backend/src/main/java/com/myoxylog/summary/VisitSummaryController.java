package com.myoxylog.summary;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import com.myoxylog.account.AccountRepository;
import com.myoxylog.auth.CurrentUser;

/** 진료용 요약: the user's own, and (read-only) that of an account the admin made (ADR-0004). */
@RestController
class VisitSummaryController {

    /** Longest summary: about three months. */
    static final int MAX_DAYS = 92;
    static final String BAD_RANGE = "기간을 다시 골라 주세요.";
    static final String NO_SUCH_ACCOUNT = "내가 만든 계정 중에 그런 계정이 없어요.";

    private final VisitSummaries summaries;
    private final AccountRepository accounts;

    VisitSummaryController(VisitSummaries summaries, AccountRepository accounts) {
        this.summaries = summaries;
        this.accounts = accounts;
    }

    record ErrorResponse(String message) {}

    @GetMapping("/api/summary")
    VisitSummary own(@AuthenticationPrincipal CurrentUser user, @RequestParam int days) {
        return summaries.lastDays(user.accountId(), user.username(), checked(days));
    }

    @GetMapping("/api/admin/accounts/{id}/summary")
    VisitSummary managed(@AuthenticationPrincipal CurrentUser admin, @PathVariable long id, @RequestParam int days) {
        var account = accounts.findManaged(admin.accountId(), id).orElseThrow(NoSuchAccountException::new);
        return summaries.lastDays(account.id(), account.username(), checked(days));
    }

    private static int checked(int days) {
        if (days < 1 || days > MAX_DAYS) throw new BadRangeException();
        return days;
    }

    @ExceptionHandler({BadRangeException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ErrorResponse badRange() {
        return new ErrorResponse(BAD_RANGE);
    }

    @ExceptionHandler(NoSuchAccountException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    ErrorResponse noSuchAccount() {
        return new ErrorResponse(NO_SUCH_ACCOUNT);
    }

    private static final class BadRangeException extends RuntimeException {}

    private static final class NoSuchAccountException extends RuntimeException {}
}
