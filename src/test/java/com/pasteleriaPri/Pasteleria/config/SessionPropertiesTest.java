package com.pasteleriaPri.Pasteleria.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class SessionPropertiesTest {

    @Autowired
    private Environment env;

    @Test
    void sessionTimeoutIsTwoHours() {
        assertThat(env.getProperty("server.servlet.session.timeout")).isEqualTo("2h");
    }

    @Test
    void sessionCookieIsHttpOnly() {
        assertThat(env.getProperty("server.servlet.session.cookie.http-only")).isEqualTo("true");
    }

    @Test
    void sessionCookieSameSiteIsLax() {
        assertThat(env.getProperty("server.servlet.session.cookie.same-site")).isEqualTo("lax");
    }
}
