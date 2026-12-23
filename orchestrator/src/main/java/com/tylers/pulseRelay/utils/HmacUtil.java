package com.tylers.pulseRelay.utils;


import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

public class HmacUtil {

    private static final String ALGORITHM = "HmacSHA256";

    public static String generateSignature(String payload,String secretKey) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            SecretKeySpec keySpec = new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8),ALGORITHM);
            mac.init(keySpec);
            byte[] rawHmac = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(rawHmac);
        } catch (Exception e) {
            throw new IllegalArgumentException("Failed to calculate HMAC",e);
        }
    }

    public static boolean isValid(String expectedSignature,String actualSignature) {
        if(expectedSignature == null || actualSignature == null) {
            return false;
        }

        return MessageDigest.isEqual(expectedSignature.getBytes(StandardCharsets.UTF_8),actualSignature.getBytes(StandardCharsets.UTF_8));
    }
}
