package com.myoxylog.reminder;

import java.net.URI;
import java.time.Clock;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.myoxylog.auth.CurrentUser;

/** 기록 알림 settings: the times, and turning reminders on or off for this phone. */
@RestController
class ReminderController {

    static final int MAX_TIMES = 6;

    /** Push services of the browsers people use; the server sends only to these. */
    private static final Set<String> PUSH_HOSTS = Set.of(
            "fcm.googleapis.com", "updates.push.services.mozilla.com", "web.push.apple.com");
    private static final List<String> PUSH_HOST_SUFFIXES = List.of(".notify.windows.com", ".push.apple.com");

    private final ReminderRepository reminders;
    private final PushSubscriptionRepository subscriptions;
    private final Reminders sender;
    private final PushServerKeys keys;
    private final Clock clock;

    ReminderController(ReminderRepository reminders, PushSubscriptionRepository subscriptions, Reminders sender,
                       PushServerKeys keys, Clock clock) {
        this.reminders = reminders;
        this.subscriptions = subscriptions;
        this.sender = sender;
        this.keys = keys;
        this.clock = clock;
    }

    record Settings(List<String> times, String publicKey) {}

    record Times(List<String> times) {}

    record Keys(String p256dh, String auth) {}

    record Subscription(String endpoint, Keys keys) {}

    record Endpoint(String endpoint) {}

    record TestResult(int sent) {}

    record ErrorResponse(String message) {}

    static class RefusedException extends RuntimeException {
        RefusedException(String message) {
            super(message);
        }
    }

    @GetMapping("/api/reminders")
    Settings settings(@AuthenticationPrincipal CurrentUser user) {
        return new Settings(reminders.times(user.accountId()).stream().map(ReminderController::format).toList(),
                keys.publicKey());
    }

    @PutMapping("/api/reminders")
    Settings setTimes(@AuthenticationPrincipal CurrentUser user, @RequestBody Times body) {
        refuseDemo(user);
        if (body.times() == null) throw new RefusedException("알림 시간을 다시 확인해 주세요.");
        var times = new TreeSet<LocalTime>();
        for (String t : body.times()) {
            try {
                times.add(LocalTime.parse(t).withSecond(0).withNano(0));
            } catch (DateTimeParseException | NullPointerException e) {
                throw new RefusedException("알림 시간을 다시 확인해 주세요.");
            }
        }
        if (times.size() > MAX_TIMES) throw new RefusedException("알림은 하루 " + MAX_TIMES + "번까지 정할 수 있어요.");
        reminders.replaceTimes(user.accountId(), List.copyOf(times));
        return settings(user);
    }

    @PostMapping("/api/push-subscriptions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void subscribe(@AuthenticationPrincipal CurrentUser user, @RequestBody Subscription body) {
        refuseDemo(user);
        if (body.endpoint() == null || body.keys() == null || !isPushService(body.endpoint())
                || !isKey(body.keys().p256dh(), 65) || !isKey(body.keys().auth(), 16)) {
            throw new RefusedException("이 폰에서는 알림을 켤 수 없어요.");
        }
        subscriptions.save(user.accountId(), body.endpoint(), body.keys().p256dh(), body.keys().auth(),
                clock.instant());
    }

    @DeleteMapping("/api/push-subscriptions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unsubscribe(@AuthenticationPrincipal CurrentUser user, @RequestBody Endpoint body) {
        if (body.endpoint() != null) subscriptions.delete(user.accountId(), body.endpoint());
    }

    /** Sends one notification now, so the user can see what a reminder looks like. */
    @PostMapping("/api/reminders/test")
    TestResult test(@AuthenticationPrincipal CurrentUser user) {
        refuseDemo(user);
        return new TestResult(sender.sendToAccount(user.accountId(), Reminders.TEST_BODY));
    }

    @ExceptionHandler(RefusedException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ErrorResponse refused(RefusedException e) {
        return new ErrorResponse(e.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ErrorResponse unreadable() {
        return new ErrorResponse("알림 설정을 다시 확인해 주세요.");
    }

    private static void refuseDemo(CurrentUser user) {
        if (user.demo()) throw new RefusedException("체험 계정에서는 알림을 쓸 수 없어요.");
    }

    static boolean isPushService(String endpoint) {
        try {
            URI uri = URI.create(endpoint);
            String host = uri.getHost();
            return "https".equals(uri.getScheme()) && host != null && uri.getPort() == -1 && uri.getUserInfo() == null
                    && (PUSH_HOSTS.contains(host) || PUSH_HOST_SUFFIXES.stream().anyMatch(host::endsWith));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static boolean isKey(String base64url, int length) {
        try {
            return base64url != null && java.util.Base64.getUrlDecoder().decode(base64url).length == length;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static String format(LocalTime t) {
        return "%02d:%02d".formatted(t.getHour(), t.getMinute());
    }
}
