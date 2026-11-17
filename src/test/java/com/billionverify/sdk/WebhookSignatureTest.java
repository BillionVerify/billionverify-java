package com.billionverify.sdk;

import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;

class WebhookSignatureTest {
    private static final String SECRET = "5c609e6893ab3b65ce8940549a030bc165762fe171e0b38f880bd570099619bf";
    private static final String BODY = "{\"event\":\"file.completed\",\"data\":{\"job_id\":\"j1\"}}";
    private static final Instant NOW = Instant.ofEpochSecond(1_700_000_000L);

    private static String sign(String body, String timestamp, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return "sha256=" + HexFormat.of().formatHex(mac.doFinal((timestamp + "." + body).getBytes(StandardCharsets.UTF_8)));
    }

    private static boolean verify(String body, String signature, String timestamp, String secret, Duration tolerance, Instant now) {
        return WebhookSignature.verify(body, signature, timestamp, secret, tolerance, now);
    }

    @Test
    void acceptsACorrectSignature() throws Exception {
        assertTrue(verify(BODY, sign(BODY, "1700000000", SECRET), "1700000000", SECRET, WebhookSignature.DEFAULT_TOLERANCE, NOW));
    }

    @Test
    void rejectsAChangedBodySecretOrTimestamp() throws Exception {
        String signature = sign(BODY, "1700000000", SECRET);
        assertFalse(verify(BODY + " ", signature, "1700000000", SECRET, WebhookSignature.DEFAULT_TOLERANCE, NOW));
        assertFalse(verify(BODY, signature, "1700000000", "other", WebhookSignature.DEFAULT_TOLERANCE, NOW));
        assertFalse(verify(BODY, signature, "1700000001", SECRET, WebhookSignature.DEFAULT_TOLERANCE, NOW));
    }

    @Test
    void rejectsOldAndFutureTimestamps() throws Exception {
        String signature = sign(BODY, "1700000000", SECRET);
        assertFalse(verify(BODY, signature, "1700000000", SECRET, WebhookSignature.DEFAULT_TOLERANCE, NOW.plusSeconds(301)));
        assertFalse(verify(BODY, signature, "1700000000", SECRET, WebhookSignature.DEFAULT_TOLERANCE, NOW.minusSeconds(301)));
        assertTrue(verify(BODY, signature, "1700000000", SECRET, WebhookSignature.DEFAULT_TOLERANCE, NOW.plusSeconds(300)));
    }

    @Test
    void zeroToleranceSkipsTheTimeCheck() throws Exception {
        assertTrue(verify(BODY, sign(BODY, "1700000000", SECRET), "1700000000", SECRET, Duration.ZERO, NOW.plusSeconds(10_000_000)));
    }

    @Test
    void rejectsMissingOrMalformedInput() throws Exception {
        String signature = sign(BODY, "1700000000", SECRET);
        assertFalse(verify(BODY, null, "1700000000", SECRET, WebhookSignature.DEFAULT_TOLERANCE, NOW));
        assertFalse(verify(BODY, signature, null, SECRET, WebhookSignature.DEFAULT_TOLERANCE, NOW));
        assertFalse(verify(BODY, signature, "yesterday", SECRET, WebhookSignature.DEFAULT_TOLERANCE, NOW));
        assertFalse(verify(BODY, "sha256=", "1700000000", SECRET, WebhookSignature.DEFAULT_TOLERANCE, NOW));
        assertFalse(verify(BODY, "sha256=zz", "1700000000", SECRET, WebhookSignature.DEFAULT_TOLERANCE, NOW));
    }

    @Test
    void rejectsAnEmptySecret() throws Exception {
        // a signature made with a one-byte key of the same blank character, so only the guard can refuse it
        assertFalse(verify(BODY, sign(BODY, "1700000000", " "), "1700000000", " ", WebhookSignature.DEFAULT_TOLERANCE, NOW));
        assertFalse(verify(BODY, sign(BODY, "1700000000", "  "), "1700000000", "  ", WebhookSignature.DEFAULT_TOLERANCE, NOW));
        assertFalse(verify(BODY, "sha256=anything", "1700000000", "", WebhookSignature.DEFAULT_TOLERANCE, NOW));
    }

    @Test
    void rejectsExtremeTimestampsWithoutOverflow() throws Exception {
        assertFalse(verify(BODY, sign(BODY, "-9223372036854775808", SECRET), "-9223372036854775808", SECRET, WebhookSignature.DEFAULT_TOLERANCE, NOW));
        assertFalse(verify(BODY, sign(BODY, "9223372036854775807", SECRET), "9223372036854775807", SECRET, WebhookSignature.DEFAULT_TOLERANCE, NOW));
        assertFalse(verify(BODY, sign(BODY, "99999999999999999999", SECRET), "99999999999999999999", SECRET, WebhookSignature.DEFAULT_TOLERANCE, NOW));
    }

    @Test
    void acceptsABareHexDigest() throws Exception {
        String bare = sign(BODY, "1700000000", SECRET).substring("sha256=".length());
        assertTrue(verify(BODY, bare, "1700000000", SECRET, WebhookSignature.DEFAULT_TOLERANCE, NOW));
    }

    @Test
    void theClientShortcutUsesTheCurrentTime() throws Exception {
        String ts = String.valueOf(Instant.now().getEpochSecond());
        assertTrue(BillionVerifyClient.verifyWebhookSignature(BODY, sign(BODY, ts, SECRET), ts, SECRET));
        String old = String.valueOf(Instant.now().getEpochSecond() - 1000);
        assertFalse(BillionVerifyClient.verifyWebhookSignature(BODY, sign(BODY, old, SECRET), old, SECRET));
    }
}
