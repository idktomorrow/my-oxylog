package com.myoxylog.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.client.RestTestClient;

import com.myoxylog.account.AdminAccountInitializer;
import com.myoxylog.demo.DemoLoginLimiter;

/**
 * Base class for HTTP-API integration tests.
 *
 * <p>Starts the whole app on a random port against a real PostgreSQL (Testcontainers), talks to it
 * only over HTTP, and resets the database and the clock before every test. All test data is
 * synthetic.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.admin.username=" + IntegrationTest.ADMIN_USERNAME,
                "app.admin.password=" + IntegrationTest.ADMIN_PASSWORD,
                "app.recognition.provider=fake",
                "app.photo.dir=build/test-photos",
                "app.demo.enabled=true",
                "app.backup.google-client-id=synthetic-client",
                "app.backup.google-client-secret=synthetic-secret",
                // Synthetic price for the fake AI, so cost limits can be tested with round numbers.
                "app.quota.prices[" + FakeRecognizer.MODEL + "].input-per-mtok=1.00",
                "app.quota.prices[" + FakeRecognizer.MODEL + "].output-per-mtok=5.00",
        })
@AutoConfigureRestTestClient
@Import(TestInfrastructure.class)
public abstract class IntegrationTest {

    /** Synthetic admin credentials used by every test. */
    protected static final String ADMIN_USERNAME = "admin";
    protected static final String ADMIN_PASSWORD = "test-admin-password";

    public static final String SESSION_COOKIE = "OXYLOG_SESSION";

    @Autowired
    protected RestTestClient http;

    @Autowired
    protected MutableClock clock;

    @Autowired
    protected FakeRecognizer recognizer;

    @Autowired
    protected FakePushGateway push;

    @Autowired
    protected FakeGoogleDrive drive;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private AdminAccountInitializer adminAccountInitializer;

    @Autowired
    private DemoLoginLimiter demoLoginLimiter;

    @BeforeEach
    void resetState() {
        clock.setInstant(TestInfrastructure.DEFAULT_NOW);
        recognizer.reset();
        push.reset();
        drive.reset();
        demoLoginLimiter.forgetAll();
        truncateAllTables();
        deletePhotoFiles();
        adminAccountInitializer.ensureAdminExists();
    }

    /** Logs in over the API and returns the session cookie value. */
    protected String login(String username, String password) {
        var result = http.post().uri("/api/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new LoginBody(username, password))
                .exchange()
                .expectStatus().isNoContent()
                .returnResult();
        return sessionCookieFrom(result.getResponseHeaders());
    }

    protected String loginAsAdmin() {
        return login(ADMIN_USERNAME, ADMIN_PASSWORD);
    }

    protected static String sessionCookieFrom(HttpHeaders headers) {
        return headers.getOrEmpty(HttpHeaders.SET_COOKIE).stream()
                .filter(c -> c.startsWith(SESSION_COOKIE + "="))
                .map(c -> c.substring(SESSION_COOKIE.length() + 1, c.indexOf(';')))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no " + SESSION_COOKIE + " cookie in response"));
    }

    public record LoginBody(String username, String password) {}

    /** The photo rows are gone, so their files go too (and backups in tests stay small). */
    private static void deletePhotoFiles() {
        Path dir = Path.of("build/test-photos");
        if (!Files.exists(dir)) return;
        try (Stream<Path> walk = Files.walk(dir)) {
            for (Path p : walk.sorted(Comparator.reverseOrder()).filter(p -> !p.equals(dir)).toList()) {
                Files.deleteIfExists(p);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void truncateAllTables() {
        List<String> tables = jdbc.sql("""
                select tablename from pg_tables
                where schemaname = 'public' and tablename <> 'flyway_schema_history'
                """).query(String.class).list();
        if (!tables.isEmpty()) {
            jdbc.sql("truncate table " + String.join(", ", tables) + " restart identity cascade").update();
        }
    }
}
