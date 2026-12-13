package com.myoxylog.demo;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import com.myoxylog.support.IntegrationTest;

/** With DEMO_ENABLED=false there is no demo button and the demo login does not exist. */
@TestPropertySource(properties = "app.demo.enabled=false")
class DemoDisabledTest extends IntegrationTest {

    @Test
    void theDemoCanBeSwitchedOff() {
        http.get().uri("/api/demo").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.enabled").isEqualTo(false);
        http.post().uri("/api/demo/login").exchange().expectStatus().isNotFound();
        http.post().uri("/api/admin/demo/reset").cookie(SESSION_COOKIE, loginAsAdmin()).exchange()
                .expectStatus().isNotFound();
    }
}
