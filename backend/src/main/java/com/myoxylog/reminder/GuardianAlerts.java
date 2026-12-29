package com.myoxylog.reminder;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.myoxylog.config.ClockConfig;

/**
 * 보호자 알림: when an account an admin made has no reading since the start of yesterday (Korean
 * time), the admin's phones are told at noon, once a day while it stays that way. It only says that
 * no reading came in; it never looks at the numbers.
 */
@Component
public class GuardianAlerts {

    /** Sent from this time on; later runs the same afternoon catch up if the server was off at noon. */
    static final LocalTime FROM = LocalTime.NOON;

    static final String TEST_BODY = "시험 알림이에요. 기록이 없으면 이렇게 알려 드릴게요.";

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("M월 d일 (E)", Locale.KOREAN);

    private final GuardianAlertRepository alerts;
    private final Reminders sender;
    private final Clock clock;

    GuardianAlerts(GuardianAlertRepository alerts, Reminders sender, Clock clock) {
        this.alerts = alerts;
        this.sender = sender;
        this.clock = clock;
    }

    @Scheduled(cron = "0 */10 12-20 * * *", zone = "Asia/Seoul")
    public void sendDue() {
        ZonedDateTime now = ZonedDateTime.now(clock.withZone(ClockConfig.KOREA));
        if (now.toLocalTime().isBefore(FROM)) return;
        LocalDate today = now.toLocalDate();
        var since = today.minusDays(1).atStartOfDay(ClockConfig.KOREA).toInstant();
        for (var quiet : alerts.quietSince(since, today)) {
            if (!alerts.claim(quiet.accountId(), today)) continue;
            sender.sendToAccount(quiet.adminId(), body(quiet));
        }
    }

    static String body(GuardianAlertRepository.Watched quiet) {
        String last = DAY.format(quiet.lastReadingAt().atZone(ClockConfig.KOREA));
        return "'" + quiet.username() + "' 계정에 어제부터 기록이 없어요. 마지막 기록은 " + last + "이에요.";
    }
}
