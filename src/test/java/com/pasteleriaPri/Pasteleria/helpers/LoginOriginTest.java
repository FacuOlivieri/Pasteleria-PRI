package com.pasteleriaPri.Pasteleria.helpers;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LoginOriginTest {

    @ParameterizedTest
    @ValueSource(strings = {"/pasteleria/checkout", "/pasteleria/admin/order/5"})
    void validInternalPathsAreKept(String raw) {
        assertEquals(Optional.of(raw), LoginOrigin.sanitize(raw));
        assertEquals(raw, LoginOrigin.targetOrHome(raw));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "//otro", "https://x", "/pasteleria/login", "/pasteleria/logout", "/pasteleria/login/x",
            "/pasteleria/logout/x", "/pasteleria/checkout\\x", "/pasteleria/%2f%2f", "/pasteleria/%5c",
            "/pasteleria/a%0a", "/pasteleria/a\nb", "/pasteleria/a\rb", "/pasteleria/a\tb", "/pasteleria/a\u007fb",
            "/pasteleria/../admin", "/pasteleria/./checkout", "/pasteleria/a;jsessionid=1", "/pasteleria//x",
            "/api/pasteleria/cart", "/pasteleria", "/pasteleriaEvil", "/pasteleriaEvil/x", "/otra", "pasteleria/x"})
    void invalidPathsAreRejected(String raw) {
        assertEquals(Optional.empty(), LoginOrigin.sanitize(raw));
        assertEquals("/pasteleria", LoginOrigin.targetOrHome(raw));
    }

    @Test
    void loginLookalikesThatAreNotLoginAreValid() {
        assertEquals(Optional.of("/pasteleria/loginfoo"), LoginOrigin.sanitize("/pasteleria/loginfoo"));
    }
}
