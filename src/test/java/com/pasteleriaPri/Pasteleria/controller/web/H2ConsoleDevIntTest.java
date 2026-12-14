package com.pasteleriaPri.Pasteleria.controller.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * RF-5: in the dev profile (H2 in memory) the database console is open without a session or
 * token. MockMvc has no console servlet, so the answer may be a 404: what matters is that
 * it is not the login redirect nor a 403.
 */
@AutoConfigureMockMvc
@SpringBootTest
@ActiveProfiles("dev")
public class H2ConsoleDevIntTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void consoleDoesNotRedirectToLoginInDev() throws Exception {
        MvcResult result = mockMvc.perform(get("/h2-console")).andReturn();

        assertThat(result.getResponse().getStatus()).isNotIn(302, 401, 403);
        assertThat(result.getResponse().getRedirectedUrl()).isNull();
    }

    @Test
    void consolePostWithoutCsrfTokenIsNotRejectedInDev() throws Exception {
        MvcResult result = mockMvc.perform(post("/h2-console/login.do")).andReturn();

        assertThat(result.getResponse().getStatus()).isNotIn(302, 401, 403);
    }

    @Test
    void consoleAllowsSameOriginFrames() throws Exception {
        MvcResult result = mockMvc.perform(get("/h2-console")).andReturn();

        assertThat(result.getResponse().getHeader("X-Frame-Options")).isEqualTo("SAMEORIGIN");
    }
}
