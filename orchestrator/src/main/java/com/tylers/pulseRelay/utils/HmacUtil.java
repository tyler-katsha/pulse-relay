package com.tylers.pulseRelay.utils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

public final class HmacUtil {

    private static final String ALGORITHM = "HmacSHA256";
    private static final String SIGNATURE_PREFIX = "sha256=";

    private HmacUtil() {
    }

    public static String signPayload(String secret, String timestamp, String body) {
        if (body == null) {
            throw new IllegalArgumentException("Body must not be null");
        }
        return signPayload(secret, timestamp, body.getBytes(StandardCharsets.UTF_8));
    }

    public static String signPayload(String secret, String timestamp, byte[] body) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalArgumentException("Secret must not be null or blank");
        }
        if (timestamp == null || timestamp.isBlank()) {
            throw new IllegalArgumentException("Timestamp must not be null or blank");
        }
        if (body == null) {
            throw new IllegalArgumentException("Body must not be null");
        }

        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM));
            mac.update(timestamp.getBytes(StandardCharsets.UTF_8));
            mac.update((byte) '.');
            byte[] rawHmac = mac.doFinal(body);
            return SIGNATURE_PREFIX + HexFormat.of().formatHex(rawHmac);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to calculate HMAC-SHA256", e);
        }
    }

    public static boolean verifySignature(String secret, String timestamp, byte[] body, String signature) {
        if (signature == null || signature.isBlank()) {
            return false;
        }
        String expected = signPayload(secret, timestamp, body);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8)
        );
    }

    public static boolean verifySignature(String secret, String timestamp, String body, String signature) {
        if (body == null) {
            return false;
        }
        return verifySignature(secret, timestamp, body.getBytes(StandardCharsets.UTF_8), signature);
    }
}