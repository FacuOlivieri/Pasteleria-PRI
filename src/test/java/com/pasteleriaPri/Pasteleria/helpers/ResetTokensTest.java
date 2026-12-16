package com.pasteleriaPri.Pasteleria.helpers;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ResetTokensTest {

    @Test
    void newToken_is32BytesInUrlSafeBase64() {
        assertTrue(ResetTokens.newToken().matches("[A-Za-z0-9_-]{43}"));
    }

    @Test
    void newToken_twoCalls_giveDifferentSecrets() {
        assertNotEquals(ResetTokens.newToken(), ResetTokens.newToken());
    }

    @Test
    void hash_isTheSha256InHexadecimal() {
        // Published SHA-256 test vector for "abc".
        String expected = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";

        assertEquals(expected, ResetTokens.hash("abc"));
        assertEquals(expected, ResetTokens.hash("abc"));
    }
}
