package com.myoxylog.reminder;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.myoxylog.config.ClockConfig;

/**
 * Sends 기록 알림 at the times each account chose (Korean time). A reminder is skipped when a
 * reading was saved within the hour before it, so a measurement just taken is not asked for again.
 */
@Component
public class Reminders {

    static final String TITLE = "산소일기";
    static final String BODY = "산소를 잴 시간이에요. 측정기 화면을 찍어 주세요.";
    static final String TEST_BODY = "시험 알림이에요. 이렇게 알려 드릴게요.";

    /** A reminder still goes out this late, e.g. when the server was restarting at that minute. */
    private static final Duration CATCH_UP = Duration.ofMinutes(10);
    private static final Duration RECENT_READING = Duration.ofHours(1);

    private static final Logger log = LoggerFactory.getLogger(Reminders.class);

    private final ReminderRepository reminders;
    private final PushSubscriptionRepository subscriptions;
    private final PushGateway push;
    private final Clock clock;

    Reminders(ReminderRepository reminders, PushSubscriptionRepository subscriptions, PushGateway push, Clock clock) {
        this.reminders = reminders;
        this.subscriptions = subscriptions;
        this.push = push;
        this.clock = clock;
    }

    @Scheduled(cron = "0 * * * * *", zone = "Asia/Seoul")
    public void sendDue() {
        LocalDateTime now = LocalDateTime.now(clock.withZone(ClockConfig.KOREA));
        LocalTime to = now.toLocalTime();
        // Near midnight the window would wrap to yesterday; start it at midnight instead.
        LocalTime from = to.toSecondOfDay() > CATCH_UP.toSeconds() ? to.minus(CATCH_UP) : LocalTime.MIN;
        for (var due : reminders.due(now.toLocalDate(), from, to)) {
            if (!reminders.claim(due, now.toLocalDate())) continue;
            if (reminders.recordedSince(due.accountId(), clock.instant().minus(RECENT_READING))) continue;
            sendToAccount(due.accountId(), BODY);
        }
    }

    /** Sends to every phone of the account. Returns how many received it. */
    int sendToAccount(long accountId, String body) {
        int sent = 0;
        for (var subscription : subscriptions.forAccount(accountId)) {
            switch (push.send(subscription, TITLE, body)) {
                case SENT -> sent++;
                case GONE -> subscriptions.delete(subscription.id());
                case FAILED -> log.warn("Reminder for account {} was not delivered", accountId);
            }
        }
        return sent;
    }
}
