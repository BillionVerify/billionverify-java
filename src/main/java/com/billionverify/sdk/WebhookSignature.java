package com.billionverify.sdk;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;

/**
 * Verifies the signature BillionVerify puts on webhook deliveries.
 *
 * <p>A delivery carries {@code X-Webhook-Signature: sha256=<hex>} and {@code X-Webhook-Timestamp}.
 * The signature is an HMAC-SHA256, keyed with the webhook secret, over
 * {@code "<timestamp>.<raw body>"}.
 */
public final class WebhookSignature {
    /** The default largest accepted age of a delivery. */
    public static final Duration DEFAULT_TOLERANCE = Duration.ofSeconds(300);

    private WebhookSignature() {
    }

    /** Verifies with the default tolerance of five minutes. */
    public static boolean verify(String payload, String signature, String timestamp, String secret) {
        return verify(payload, signature, timestamp, secret, DEFAULT_TOLERANCE, Instant.now());
    }

    /**
     * @param payload    the raw request body, exactly as received
     * @param signature  the {@code X-Webhook-Signature} header
     * @param timestamp  the {@code X-Webhook-Timestamp} header (Unix seconds)
     * @param secret     the secret returned when the webhook was created
     * @param tolerance  the largest accepted age (either direction); zero or negative skips the check
     * @param now        the current time
     * @return true when the signature matches and the timestamp is inside the tolerance
     */
    public static boolean verify(String payload, String signature, String timestamp, String secret,
                                 Duration tolerance, Instant now) {
        if (payload == null || signature == null || timestamp == null || secret == null || secret.isBlank()) {
            return false;
        }
        long ts;
        try {
            ts = Long.parseLong(timestamp.trim());
        } catch (NumberFormatException e) {
            return false;
        }
        if (ts < 0) {
            return false;
        }
        if (tolerance != null && !tolerance.isZero() && !tolerance.isNegative()) {
            long diff = Math.abs(now.getEpochSecond() - ts);
            if (diff > tolerance.getSeconds()) {
                return false;
            }
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] hash = mac.doFinal((timestamp + "." + payload).getBytes(StandardCharsets.UTF_8));
            String expected = "sha256=" + hex(hash);
            String given = signature.trim();
            if (!given.startsWith("sha256=")) {
                given = "sha256=" + given;
            }
            return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                given.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            return false;
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            out.append(String.format("%02x", b));
        }
        return out.toString();
    }
}
