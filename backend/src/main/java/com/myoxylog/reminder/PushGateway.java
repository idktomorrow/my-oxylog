package com.myoxylog.reminder;

/** Delivers one notification to one phone. The real one is web push; tests use a fake. */
public interface PushGateway {

    enum Result { SENT, GONE, FAILED }

    /** GONE: the phone turned reminders off or the app was removed, so forget this subscription. */
    Result send(PushSubscription to, String title, String body);
}
