package com.myoxylog.reminder;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * The server's web push key pair (VAPID, RFC 8292). Made on first use and kept in the database, so
 * phones that already turned reminders on keep receiving them after a restart.
 */
@Component
class PushServerKeys {

    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64_IN = Base64.getUrlDecoder();

    private final JdbcClient jdbc;
    private final Clock clock;
    private volatile Keys keys;

    private record Keys(String publicKey, ECPrivateKey privateKey) {}

    PushServerKeys(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** What the browser needs to subscribe (applicationServerKey), base64url. */
    String publicKey() {
        return keys().publicKey();
    }

    /** The Authorization header value for one push service (its origin is the token's audience). */
    String authorization(String audience) {
        Keys k = keys();
        long exp = clock.instant().plus(Duration.ofHours(12)).getEpochSecond();
        String header = B64.encodeToString("{\"typ\":\"JWT\",\"alg\":\"ES256\"}".getBytes(StandardCharsets.UTF_8));
        String claims = B64.encodeToString("{\"aud\":\"%s\",\"exp\":%d}".formatted(audience, exp)
                .getBytes(StandardCharsets.UTF_8));
        try {
            var signer = Signature.getInstance("SHA256withECDSAinP1363Format");
            signer.initSign(k.privateKey());
            signer.update((header + "." + claims).getBytes(StandardCharsets.US_ASCII));
            String token = header + "." + claims + "." + B64.encodeToString(signer.sign());
            return "vapid t=" + token + ", k=" + k.publicKey();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private Keys keys() {
        Keys k = keys;
        if (k == null) {
            synchronized (this) {
                if (keys == null) keys = loadOrCreate();
                k = keys;
            }
        }
        return k;
    }

    private Keys loadOrCreate() {
        var pair = WebPushCrypto.newKeyPair();
        jdbc.sql("insert into push_server_key (id, public_key, private_key) values (1, ?, ?) on conflict do nothing")
                .params(B64.encodeToString(WebPushCrypto.rawPublic((ECPublicKey) pair.getPublic())),
                        B64.encodeToString(WebPushCrypto.rawPrivate((ECPrivateKey) pair.getPrivate())))
                .update();
        var row = jdbc.sql("select public_key, private_key from push_server_key where id = 1")
                .query((rs, n) -> new String[] {rs.getString(1), rs.getString(2)})
                .single();
        try {
            return new Keys(row[0], WebPushCrypto.privateKey(B64_IN.decode(row[1])));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("push_server_key is not a P-256 key", e);
        }
    }
}
