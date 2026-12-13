package com.myoxylog.photo;

import java.nio.file.Path;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param dir                   folder the photo files are written to (back it up: ADR-0005)
 * @param unconfirmedRetention  how long an uploaded photo waits for its reading to be saved before
 *                              it is removed
 */
@ConfigurationProperties("app.photo")
record PhotoProperties(
        @DefaultValue("data/photos") Path dir,
        @DefaultValue("24h") Duration unconfirmedRetention) {}
