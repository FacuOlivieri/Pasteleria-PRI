package com.pasteleriaPri.Pasteleria.controller.rest;

import com.pasteleriaPri.Pasteleria.support.TestAuth;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** The CSRF token endpoint of the API (spec 004, RF-24, RF-25, RNF-2, RNF-4). Verifies V1, V2 and V3 of the plan. */
@ExtendWith(OutputCaptureExtension.class)
@AutoConfigureMockMvc
@SpringBootTest(properties = {"logging.level.org.springframework.web=DEBUG",
        "logging.level.org.springframework.security=DEBUG"})
@AutoConfigureTestDatabase
@ActiveProfiles("test")
class CsrfTokenEndpointIntTest {

    private static final String CSRF = "/api/pasteleria/csrf";
    private static final String ADMIN_PRODUCT = "/api/pasteleria/admin/product";
    // A write open to everybody that needs a token: a valid token gets past the CSRF check (any non-403 answer).
    private static final String CART_WRITE = "/api/pasteleria/cart/items/999999/increment";
    private static final String PASSWORD = "Abcd1234!";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    private MockHttpServletResponse run(RequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn().getResponse();
    }

    private JsonNode body(MockHttpServletResponse response) throws Exception {
        return objectMapper.readTree(response.getContentAsString());
    }

    private String readToken(MockHttpSession session, RequestPostProcessor... as) throws Exception {
        var request = get(CSRF).session(session);
        for (RequestPostProcessor p : as) {
            request.with(p);
        }
        return body(run(request)).get("token").asString();
    }

    private int cartWriteWith(MockHttpSession session, String token) throws Exception {
        return run(post(CART_WRITE).session(session).header("X-CSRF-TOKEN", token)).getStatus();
    }

    private int createProductWith(MockHttpSession session, String token) throws Exception {
        return run(post(ADMIN_PRODUCT).session(session).with(TestAuth.admin()).header("X-CSRF-TOKEN", token)
                .param("prodNameDTO", "P-" + UUID.randomUUID()).param("prodPriceDTO", "10")
                .param("prodDescriptionDTO", "d")).getStatus();
    }

    private List<String> fieldNames(JsonNode json) {
        List<String> names = new ArrayList<>();
        json.propertyNames().forEach(names::add);
        return names;
    }

    @Test
    void guestGetsOnlyTokenAndHeaderNameAndASessionCookie() throws Exception {
        var result = mockMvc.perform(get(CSRF)).andReturn();
        MockHttpServletResponse response = result.getResponse();

        assertThat(response.getStatus()).isEqualTo(200);
        JsonNode json = body(response);
        assertThat(fieldNames(json)).containsExactlyInAnyOrder("token", "headerName");
        assertThat(json.get("token").asString()).isNotBlank();
        assertThat(json.get("headerName").asString()).isEqualTo("X-CSRF-TOKEN");
        // V2: reading the token created the session for the guest and stored the token in it.
        // (MockMvc has no container, so the Set-Cookie header itself is checked in CsrfTokenCookieIntTest.)
        assertThat(result.getRequest().getSession(false)).isNotNull();
        assertThat(result.getRequest().getSession(false).getAttributeNames().asIterator())
                .toIterable().anyMatch(name -> name.contains("CSRF_TOKEN"));
    }

    @Test
    void clientAndAdminGetTheSameTwoFieldsAndNothingOfTheirData() throws Exception {
        for (RequestPostProcessor who : List.of(TestAuth.client(), TestAuth.admin())) {
            MockHttpServletResponse response = run(get(CSRF).with(who));

            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(fieldNames(body(response))).containsExactlyInAnyOrder("token", "headerName");
            assertThat(response.getContentAsString()).doesNotContain("test.com");
        }
    }

    // V3: our explicit no-store coexists with the Security defaults without being duplicated or overwritten.
    @Test
    void responseIsNeverCached() throws Exception {
        MockHttpServletResponse response = run(get(CSRF));

        assertThat(response.getHeaders("Cache-Control")).hasSize(1);
        assertThat(response.getHeader("Cache-Control")).contains("no-store");
    }

    // V3: CORS stays off, also for a request that comes from another origin.
    @Test
    void noCorsHeaderEvenFromAnotherOrigin() throws Exception {
        MockHttpServletResponse plain = run(get(CSRF));
        MockHttpServletResponse crossOrigin = run(get(CSRF).header("Origin", "https://otra.example"));

        assertThat(plain.getHeader("Access-Control-Allow-Origin")).isNull();
        assertThat(crossOrigin.getHeader("Access-Control-Allow-Origin")).isNull();
    }

    // V1: the value the endpoint hands out is accepted in the header of a real write, in the same session.
    @Test
    void tokenFromTheEndpointIsAcceptedInARealAdminWrite() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String token = readToken(session, TestAuth.admin());

        assertThat(createProductWith(session, token)).isEqualTo(201);
    }

    // V1: the masked token may differ between reads; whatever the endpoint gives must work. No equality is asserted.
    @Test
    void everyReadInTheSameSessionIsAccepted() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String first = readToken(session);
        String second = readToken(session);

        assertThat(cartWriteWith(session, first)).isNotEqualTo(403);
        assertThat(cartWriteWith(session, second)).isNotEqualTo(403);
    }

    @Test
    void invalidTokenIsStillDenied() throws Exception {
        MockHttpSession session = new MockHttpSession();
        readToken(session);

        assertThat(cartWriteWith(session, "not-a-token")).isEqualTo(403);
    }

    // RF-25: the login changes the session; a token read before it no longer works, one read after it does.
    @Test
    void tokenReadBeforeLoginStopsWorkingAndOneReadAfterWorks() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String email = UUID.randomUUID() + "@test.com";
        mockMvc.perform(post("/pasteleria/client").with(csrf())
                .param("usernameDTO", "Ana").param("surnameDTO", "Perez")
                .param("addressDTO", "Calle 123").param("cityDTO", "Cordoba")
                .param("phoneDTO", "15500300").param("emailDTO", email).param("passwordDTO", PASSWORD));
        String before = readToken(session);

        MockHttpServletResponse login = run(post("/pasteleria/login").session(session).header("X-CSRF-TOKEN", before)
                .param("emailDTO", email).param("passwordDTO", PASSWORD));

        assertThat(login.getStatus()).isEqualTo(302);
        assertThat(cartWriteWith(session, before)).isEqualTo(403);
        assertThat(cartWriteWith(session, readToken(session))).isNotEqualTo(403);
    }

    // RF-25: the logout ends the session; a token read before it is worthless.
    @Test
    void tokenReadBeforeLogoutStopsWorking() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String before = readToken(session);

        run(post("/pasteleria/logout").session(session));

        assertThat(cartWriteWith(session, before)).isEqualTo(403);
    }

    @Test
    void writesToTheEndpointAnswerMethodNotAllowedAsJson() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String token = readToken(session);

        MockHttpServletResponse response = run(delete(CSRF).session(session).header("X-CSRF-TOKEN", token));

        assertThat(response.getStatus()).isEqualTo(405);
        assertThat(response.getContentType()).isEqualTo("application/json");
        assertThat(body(response).get("status").asInt()).isEqualTo(405);
    }

    // RNF-2: the capture is real (the request itself appears in it) and the token does not.
    @Test
    void tokenNeverAppearsInTheLog(CapturedOutput output) throws Exception {
        MockHttpSession session = new MockHttpSession();
        String token = readToken(session);

        assertThat(token).isNotBlank();
        assertThat(output.getAll()).contains(CSRF);
        assertThat(output.getAll()).doesNotContain(token);
    }
}
