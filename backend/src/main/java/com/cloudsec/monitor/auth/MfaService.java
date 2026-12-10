package com.cloudsec.monitor.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;

@Service
public class MfaService {

    private static final Logger log = LoggerFactory.getLogger(MfaService.class);
    private static final int TIME_STEP_SECONDS = 30;
    private static final int CODE_DIGITS = 6;
    private static final int MODULUS = 1_000_000;
    private static final char[] BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".toCharArray();

    @Value("${spring.profiles.active:dev}")
    private String activeProfile;

    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * Generates a 160-bit secret encoded as RFC 4648 Base32 (32 uppercase A-Z/2-7 chars)
     * so standard authenticator apps (Microsoft/Google Authenticator, Authy) and otpauth:// URIs decode it accurately.
     */
    public String generateSecret() {
        byte[] buffer = new byte[20];
        secureRandom.nextBytes(buffer);
        return encodeBase32(buffer);
    }

    public boolean verifyCode(String secret, String code) {
        if (secret == null || code == null || code.length() != CODE_DIGITS) {
            return false;
        }

        try {
            int inputCode = Integer.parseInt(code);
            long currentWindow = Instant.now().getEpochSecond() / TIME_STEP_SECONDS;

            // Check current window and +/- 1 window for clock skew tolerance
            for (long i = -1; i <= 1; i++) {
                int expected = generateTotp(secret, currentWindow + i);
                if (expected == inputCode) {
                    return true;
                }
            }
        } catch (NumberFormatException e) {
            return false;
        }

        return false;
    }

    public void logDevMfaCode(String email, String secret) {
        if ("dev".equalsIgnoreCase(activeProfile)) {
            long currentWindow = Instant.now().getEpochSecond() / TIME_STEP_SECONDS;
            int code = generateTotp(secret, currentWindow);
            log.info("\n======================================================\n[DEV MFA CODE] User: {} -> Current 6-digit Code: {}\n======================================================",
                    email, String.format("%06d", code));
        }
    }

    int generateTotp(String secret, long timeWindow) {
        try {
            byte[] keyBytes = decodeSecret(secret);
            byte[] data = ByteBuffer.allocate(8).putLong(timeWindow).array();

            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(keyBytes, "HmacSHA1"));
            byte[] hash = mac.doFinal(data);

            int offset = hash[hash.length - 1] & 0xf;
            int binary = ((hash[offset] & 0x7f) << 24)
                    | ((hash[offset + 1] & 0xff) << 16)
                    | ((hash[offset + 2] & 0xff) << 8)
                    | (hash[offset + 3] & 0xff);

            return binary % MODULUS;
        } catch (Exception e) {
            throw new RuntimeException("Error computing TOTP", e);
        }
    }

    static byte[] decodeSecret(String secret) {
        String trimmed = secret.trim();
        // Legacy secrets before Base32 fix were 27-char Base64Url strings (may contain a-z, 0, 1, 8, 9, -, _)
        boolean hasLowerOrNonBase32 = trimmed.chars().anyMatch(c ->
                (c >= 'a' && c <= 'z') || c == '0' || c == '1' || c == '8' || c == '9' || c == '-' || c == '_');
        if (!hasLowerOrNonBase32 && trimmed.matches("^[A-Z2-7=\\s]+$")) {
            return decodeBase32(trimmed);
        }
        return Base64.getUrlDecoder().decode(trimmed);
    }

    static String encodeBase32(byte[] data) {
        StringBuilder sb = new StringBuilder((data.length * 8 + 4) / 5);
        int buffer = 0;
        int bitsLeft = 0;
        for (byte b : data) {
            buffer = (buffer << 8) | (b & 0xFF);
            bitsLeft += 8;
            while (bitsLeft >= 5) {
                bitsLeft -= 5;
                sb.append(BASE32_ALPHABET[(buffer >> bitsLeft) & 0x1F]);
            }
        }
        if (bitsLeft > 0) {
            sb.append(BASE32_ALPHABET[(buffer << (5 - bitsLeft)) & 0x1F]);
        }
        return sb.toString();
    }

    static byte[] decodeBase32(String input) {
        String normalized = input.replaceAll("[\\s=-]+", "").toUpperCase(Locale.ROOT);
        byte[] out = new byte[(normalized.length() * 5) / 8];
        int buffer = 0;
        int bitsLeft = 0;
        int idx = 0;
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            int val;
            if (c >= 'A' && c <= 'Z') {
                val = c - 'A';
            } else if (c >= '2' && c <= '7') {
                val = 26 + (c - '2');
            } else {
                throw new IllegalArgumentException("Invalid Base32 character: " + c);
            }
            buffer = (buffer << 5) | val;
            bitsLeft += 5;
            if (bitsLeft >= 8) {
                bitsLeft -= 8;
                out[idx++] = (byte) ((buffer >> bitsLeft) & 0xFF);
            }
        }
        return idx == out.length ? out : Arrays.copyOf(out, idx);
    }
}
