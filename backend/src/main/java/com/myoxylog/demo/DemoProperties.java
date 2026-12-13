package com.myoxylog.demo;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 체험 계정 (demo account).
 *
 * @param enabled    show the "체험해 보기" button and let it log in; off by default
 * @param username   the demo account's username (shown on screen); nobody can log in with it by password
 * @param dailyLimit recognitions per Korean day for the demo account
 * @param days       how many days back the synthetic readings go
 * @param maxPhotos  photos the demo account may hold (synthetic ones included) before uploads stop
 * @param loginsPerIpPerHour demo button presses one client address may make per hour
 * @param maxSessions demo logins kept at once; the least recently used are ended beyond this
 */
@ConfigurationProperties("app.demo")
record DemoProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("demo") String username,
        @DefaultValue("10") int dailyLimit,
        @DefaultValue("42") int days,
        @DefaultValue("60") int maxPhotos,
        @DefaultValue("10") int loginsPerIpPerHour,
        @DefaultValue("200") int maxSessions) {}
