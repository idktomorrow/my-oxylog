package com.myoxylog.auth;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.session")
public record SessionProperties(Duration idleTimeout, boolean secureCookie) {}
