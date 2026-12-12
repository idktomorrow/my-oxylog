package com.myoxylog.calendar;

import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.myoxylog.auth.CurrentUser;

@RestController
class CalendarController {

    private final Calendars calendars;

    CalendarController(Calendars calendars) {
        this.calendars = calendars;
    }

    /** The logged-in user's own calendar for {@code month} (YYYY-MM; default: this month in Korea). */
    @GetMapping("/api/calendar")
    CalendarMonth month(@AuthenticationPrincipal CurrentUser user, @RequestParam Optional<String> month) {
        return calendars.month(user.accountId(), month.orElse(null));
    }

    /** Applies wherever a calendar is asked for (the user's own, or an admin's view of an account). */
    @RestControllerAdvice
    static class InvalidMonthErrors {
        record ErrorResponse(String message) {}

        @ExceptionHandler(InvalidMonthException.class)
        @ResponseStatus(HttpStatus.BAD_REQUEST)
        ErrorResponse invalidMonth() {
            return new ErrorResponse("달을 잘못 골랐어요. 다시 골라 주세요.");
        }
    }
}
