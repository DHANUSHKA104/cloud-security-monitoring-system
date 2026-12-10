package com.cloudsec.monitor.auth;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class MfaServiceTest {

    private final MfaService mfaService = new MfaService();

    @Test
    void generateSecretProducesValid32CharRfc4648Base32Secret() {
        String secret = mfaService.generateSecret();
        assertNotNull(secret);
        assertEquals(32, secret.length());
        assertTrue(secret.matches("^[A-Z2-7]{32}$"), "Expected uppercase Base32 secret, got: " + secret);
        assertEquals(20, MfaService.decodeBase32(secret).length);
    }

    @Test
    void base32TotpMatchesRfc6238TestVector() {
        // RFC 6238 SHA-1 secret "12345678901234567890" encoded as Base32
        String rfcSecretBase32 = MfaService.encodeBase32("12345678901234567890".getBytes(StandardCharsets.US_ASCII));
        assertEquals("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ", rfcSecretBase32);

        // At epoch 59 (time step 1), RFC 6238 Appendix B 8-digit SHA-1 value is 94287082 -> 6-digit 287082
        assertEquals(287082, mfaService.generateTotp(rfcSecretBase32, 59L / 30L));
    }

    @Test
    void verifyCodeAcceptsCurrentAndSkewedWindowForBase32AndLegacyBase64Url() {
        String base32Secret = mfaService.generateSecret();
        long currentWindow = Instant.now().getEpochSecond() / 30L;

        String currentCode = String.format("%06d", mfaService.generateTotp(base32Secret, currentWindow));
        String prevCode = String.format("%06d", mfaService.generateTotp(base32Secret, currentWindow - 1));
        assertTrue(mfaService.verifyCode(base32Secret, currentCode));
        assertTrue(mfaService.verifyCode(base32Secret, prevCode));
        assertFalse(mfaService.verifyCode(base32Secret, "00000"));
        assertFalse(mfaService.verifyCode(base32Secret, "abcdef"));

        // Legacy 27-char Base64Url secret continues to decode cleanly
        String legacySecret = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("12345678901234567890".getBytes(StandardCharsets.US_ASCII));
        String legacyCode = String.format("%06d", mfaService.generateTotp(legacySecret, currentWindow));
        assertTrue(mfaService.verifyCode(legacySecret, legacyCode));
    }
}
