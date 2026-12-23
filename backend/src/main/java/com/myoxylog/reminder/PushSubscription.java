package com.myoxylog.reminder;

/** One phone or browser that receives reminders. Keys are base64url, as the browser gives them. */
public record PushSubscription(long id, long accountId, String endpoint, String p256dh, String auth) {}
