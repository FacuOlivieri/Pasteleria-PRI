package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.support.TestAuth;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.WebAttributes;
import org.springframework.security.web.csrf.DefaultCsrfToken;
import org.springframework.security.web.csrf.InvalidCsrfTokenException;
import org.springframework.security.web.csrf.MissingCsrfTokenException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Access-denied page (RF-8, RF-21 text, RF-28 no page on the API) and RF-10. */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
class ErrorWebControllerIntTest {

    private static final String PAGE = "/pasteleria/error/forbidden";
    private static final String ROLE_MSG = "No tienes permiso para acceder a esta página.";
    private static final String CSRF_MSG = "Tu sesión venció o el formulario ya no es válido. Vuelve a intentarlo.";

    @Autowired
    private MockMvc mockMvc;

    private MvcResult run(org.springframework.test.web.servlet.RequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn();
    }

    @Test
    void clientOnAnyAdminRouteIsForwardedToTheForbiddenPageAndKeepsTheSession() throws Exception {
        for (String path : new String[]{"/pasteleria/admin", "/pasteleria/admin/product", "/pasteleria/admin/xyz"}) {
            MockHttpServletResponse r = run(get(path).with(TestAuth.client())).getResponse();

            assertThat(r.getStatus()).as(path).isEqualTo(403);
            assertThat(r.getForwardedUrl()).as(path).isEqualTo(PAGE);
        }
    }

    @Test
    void clientWritingToThePanelIsForwardedEvenWithPost() throws Exception {
        MockHttpServletResponse r = run(post("/pasteleria/admin/product/1/delete").with(TestAuth.client())).getResponse();

        assertThat(r.getStatus()).isEqualTo(403);
        assertThat(r.getForwardedUrl()).isEqualTo(PAGE);
    }

    @Test
    void forbiddenPageShowsThePermissionMessageWith403() throws Exception {
        for (RequestPostProcessor who : new RequestPostProcessor[]{TestAuth.client(), TestAuth.admin()}) {
            MockHttpServletResponse r = run(get(PAGE).with(who)).getResponse();

            assertThat(r.getStatus()).isEqualTo(403);
            assertThat(r.getContentAsString()).contains(ROLE_MSG).contains("Volver al inicio").contains("/pasteleria\"");
        }
    }

    @Test
    void forbiddenPageIsPublicSoAGuestSeesTheMessageInsteadOfTheLogin() throws Exception {
        MockHttpServletResponse r = run(get(PAGE)).getResponse();

        assertThat(r.getStatus()).isEqualTo(403);
        assertThat(r.getRedirectedUrl()).isNull();
        assertThat(r.getContentAsString()).contains(ROLE_MSG);
    }

    @Test
    void forbiddenPageAnswersAForwardedPostToo() throws Exception {
        MockHttpServletResponse r = run(post(PAGE).with(csrf()).with(TestAuth.client())).getResponse();

        assertThat(r.getStatus()).isEqualTo(403);
        assertThat(r.getContentAsString()).contains(ROLE_MSG);
    }

    @Test
    void csrfExceptionsShowTheCsrfMessage() throws Exception {
        AccessDeniedException[] causes = {new InvalidCsrfTokenException(new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", "t"), "x"), new MissingCsrfTokenException("x")};
        for (AccessDeniedException cause : causes) {
            MockHttpServletResponse r = run(MockMvcRequestBuilders.get(PAGE)
                    .requestAttr(WebAttributes.ACCESS_DENIED_403, cause)).getResponse();

            assertThat(r.getStatus()).isEqualTo(403);
            assertThat(r.getContentAsString()).contains(CSRF_MSG).doesNotContain(ROLE_MSG);
        }
    }

    @Test
    void plainAccessDeniedExceptionShowsThePermissionMessage() throws Exception {
        MockHttpServletResponse r = run(get(PAGE).requestAttr(WebAttributes.ACCESS_DENIED_403,
                new AccessDeniedException("denied"))).getResponse();

        assertThat(r.getContentAsString()).contains(ROLE_MSG).doesNotContain(CSRF_MSG);
    }

    @Test
    void adminApiAnswers403WithoutHtmlPageNorForward() throws Exception {
        MockHttpServletResponse r = run(get("/api/pasteleria/admin/product").with(TestAuth.client())).getResponse();

        assertThat(r.getStatus()).isEqualTo(403);
        assertThat(r.getForwardedUrl()).isNull();
        assertThat(r.getRedirectedUrl()).isNull();
        assertThat(r.getContentAsString()).doesNotContain("<html");
    }

    @Test
    void authenticatedOnAMissingNonAdminRouteSeesNotFound() throws Exception {
        assertThat(run(get("/pasteleria/inexistente").with(TestAuth.client())).getResponse().getStatus()).isEqualTo(404);
        assertThat(run(get("/otra-ruta").with(TestAuth.admin())).getResponse().getStatus()).isEqualTo(404);
    }
}
