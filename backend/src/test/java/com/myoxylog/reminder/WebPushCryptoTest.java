package com.myoxylog.reminder;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECPrivateKeySpec;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.Base64;

import org.junit.jupiter.api.Test;

/** The encryption against the worked example of RFC 8291, section 5. */
class WebPushCryptoTest {

    private static final Base64.Decoder B64 = Base64.getUrlDecoder();

    @Test
    void encryptsTheRfc8291ExampleToTheSameBytes() throws Exception {
        byte[] authSecret = B64.decode("BTBZMqHH6r4Tts7J_aSIgg");
        byte[] receiverPublic = B64.decode(
                "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4");
        byte[] senderPublic = B64.decode(
                "BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8");
        byte[] senderPrivate = B64.decode("yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw");
        byte[] expected = B64.decode("DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27ml"
                + "mlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A_yl95bQpu6cVPT"
                + "pK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN");

        ECPublicKey senderPublicKey = WebPushCrypto.publicKey(senderPublic);
        var senderPrivateKey = KeyFactory.getInstance("EC").generatePrivate(
                new ECPrivateKeySpec(new BigInteger(1, senderPrivate), senderPublicKey.getParams()));
        byte[] salt = Arrays.copyOf(expected, 16);

        byte[] body = WebPushCrypto.encrypt("When I grow up, I want to be a watermelon".getBytes(StandardCharsets.US_ASCII),
                receiverPublic, authSecret, new KeyPair(senderPublicKey, senderPrivateKey), salt);

        assertThat(body).isEqualTo(expected);
    }

    @Test
    void rawKeysRoundTrip() throws Exception {
        var pair = WebPushCrypto.newKeyPair();
        byte[] raw = WebPushCrypto.rawPublic((ECPublicKey) pair.getPublic());
        assertThat(raw).hasSize(65);
        assertThat(WebPushCrypto.rawPublic(WebPushCrypto.publicKey(raw))).isEqualTo(raw);
    }
}
