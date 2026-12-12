package com.myoxylog.chart;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import com.myoxylog.auth.CurrentUser;

@RestController
class ChartController {

    /** Longest range the chart offers (about a year). */
    private static final int MAX_DAYS = 366;
    private static final String BAD_RANGE = "기간을 다시 골라 주세요.";

    private final Charts charts;

    ChartController(Charts charts) {
        this.charts = charts;
    }

    record ErrorResponse(String message) {}

    /** Chart data of the logged-in user's own readings for the last {@code days} Korean days, today included. */
    @GetMapping("/api/chart")
    ChartData chart(@AuthenticationPrincipal CurrentUser user, @RequestParam int days) {
        if (days < 1 || days > MAX_DAYS) {
            throw new BadRangeException();
        }
        return charts.lastDays(user.accountId(), days);
    }

    @ExceptionHandler({BadRangeException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ErrorResponse badRange() {
        return new ErrorResponse(BAD_RANGE);
    }

    private static final class BadRangeException extends RuntimeException {}
}
