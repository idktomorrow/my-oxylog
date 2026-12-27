package com.myoxylog.support;

import java.time.Instant;
import java.time.ZoneId;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Beans shared by every integration test: one real PostgreSQL container, a clock tests can move
 * and a fake recognizer.
 * The Spring test context cache keeps both alive across test classes.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestInfrastructure {

    public static final Instant DEFAULT_NOW = Instant.parse("2026-01-15T00:00:00Z");

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:18-alpine");
    }

    @Bean
    @Primary
    MutableClock testClock() {
        return new MutableClock(DEFAULT_NOW, ZoneId.of("Asia/Seoul"));
    }

    /** Replaces the real AI (app.recognition.provider=fake in tests), so no paid API is ever called. */
    @Bean
    FakeRecognizer fakeRecognizer() {
        return new FakeRecognizer();
    }

    /** Replaces web push, so reminders are recorded instead of sent to Google's push service. */
    @Bean
    @Primary
    FakePushGateway fakePushGateway() {
        return new FakePushGateway();
    }

    /** Replaces Google sign-in and Drive, so backups are kept in memory instead of uploaded. */
    @Bean
    @Primary
    FakeGoogleDrive fakeGoogleDrive() {
        return new FakeGoogleDrive();
    }
}
