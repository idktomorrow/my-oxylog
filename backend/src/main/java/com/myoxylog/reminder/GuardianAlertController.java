package com.myoxylog.reminder;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.myoxylog.auth.CurrentUser;

/** 보호자 알림 on the admin screen. /api/admin/** is for admins only (SecurityConfig). */
@RestController
class GuardianAlertController {

    private final GuardianAlertRepository alerts;
    private final PushSubscriptionRepository subscriptions;
    private final Reminders sender;
    private final PushServerKeys keys;

    GuardianAlertController(GuardianAlertRepository alerts, PushSubscriptionRepository subscriptions,
                            Reminders sender, PushServerKeys keys) {
        this.alerts = alerts;
        this.subscriptions = subscriptions;
        this.sender = sender;
        this.keys = keys;
    }

    /** devices: how many phones or browsers of this admin get notifications. */
    record Status(boolean enabled, int devices, String publicKey) {}

    record Enabled(boolean enabled) {}

    record TestResult(int sent) {}

    @GetMapping("/api/admin/guardian-alert")
    Status status(@AuthenticationPrincipal CurrentUser admin) {
        return new Status(alerts.enabled(admin.accountId()), subscriptions.forAccount(admin.accountId()).size(),
                keys.publicKey());
    }

    @PutMapping("/api/admin/guardian-alert")
    Status setEnabled(@AuthenticationPrincipal CurrentUser admin, @RequestBody Enabled body) {
        alerts.setEnabled(admin.accountId(), body.enabled());
        return status(admin);
    }

    @PostMapping("/api/admin/guardian-alert/test")
    TestResult test(@AuthenticationPrincipal CurrentUser admin) {
        return new TestResult(sender.sendToAccount(admin.accountId(), GuardianAlerts.TEST_BODY));
    }
}
