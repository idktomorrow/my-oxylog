package com.myoxylog.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.myoxylog.support.IntegrationTest;

class AccountSecurityTest extends IntegrationTest {

    @Autowired
    JdbcClient jdbc;

    @Test
    void thereIsNoSignUp() {
        for (String path : new String[] {"/api/signup", "/api/register", "/api/accounts"}) {
            http.post().uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new LoginBody("stranger", "stranger-password"))
                    .exchange()
                    .expectStatus().isUnauthorized();
        }
        http.post().uri("/api/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new LoginBody("stranger", "stranger-password"))
                .exchange()
                .expectStatus().isUnauthorized();
    }

    /**
     * The one deliberate peek at the database: a stored hash is not visible through the API, and
     * "password is never stored in plain text" is exactly the property we need to check.
     */
    @Test
    void passwordIsStoredOnlyAsAHash() {
        String stored = jdbc.sql("select password_hash from account where username = ?")
                .param(ADMIN_USERNAME)
                .query(String.class)
                .single();

        assertThat(stored).doesNotContain(ADMIN_PASSWORD).startsWith("{bcrypt}$2");
    }
}
