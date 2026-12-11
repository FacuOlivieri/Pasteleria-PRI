package com.pasteleriaPri.Pasteleria.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class PasswordEncoderConfigTest {

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void encodeIsSaltedAndBothHashesMatch() {
        String raw = "Abcd1234!";

        String first = passwordEncoder.encode(raw);
        String second = passwordEncoder.encode(raw);

        assertThat(first).isNotEqualTo(second).isNotEqualTo(raw);
        assertThat(passwordEncoder.matches(raw, first)).isTrue();
        assertThat(passwordEncoder.matches(raw, second)).isTrue();
    }
}
