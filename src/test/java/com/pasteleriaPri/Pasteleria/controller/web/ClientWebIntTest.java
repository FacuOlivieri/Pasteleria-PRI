package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(OutputCaptureExtension.class)
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
public class ClientWebIntTest {

    private static final String PASSWORD = "Abcd1234!";
    private static final String LOGIN_ERROR = "El email o la contraseña no son correctos.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ClientRepository repo;

    private String uniqueEmail() {
        return UUID.randomUUID() + "@test.com";
    }

    private MvcResult register(String email, String password) throws Exception {
        return mockMvc.perform(post("/pasteleria/client").with(csrf())
                        .param("usernameDTO", "Ana")
                        .param("surnameDTO", "Perez")
                        .param("addressDTO", "Calle 123")
                        .param("cityDTO", "Cordoba")
                        .param("phoneDTO", "15500300")
                        .param("emailDTO", email)
                        .param("passwordDTO", password))
                .andReturn();
    }

    private MvcResult login(String email, String password) throws Exception {
        return login(new MockHttpSession(), email, password);
    }

    private MvcResult login(MockHttpSession session, String email, String password) throws Exception {
        return mockMvc.perform(post("/pasteleria/login").with(csrf()).session(session)
                        .param("emailDTO", email)
                        .param("passwordDTO", password))
                .andReturn();
    }

    @Test
    void invalidRegistrationClearsPasswordInFlash() throws Exception {
        String email = uniqueEmail();

        MvcResult result = register(email, "weak");

        assertThat(result.getResponse().getStatus()).isEqualTo(302);
        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/pasteleria/client/new");
        ClientDTO flashed = (ClientDTO) result.getFlashMap().get("clientDTO");
        assertThat(flashed).isNotNull();
        assertThat(flashed.getEmailDTO()).isEqualTo(email);
        assertThat(flashed.getPasswordDTO()).isNull();
        assertThat(result.getFlashMap().get("registerError")).isNotNull();
    }

    @Test
    void duplicateEmailRegistrationClearsPasswordInFlash() throws Exception {
        String email = uniqueEmail();
        register(email, PASSWORD);

        MvcResult result = register(email, PASSWORD);

        ClientDTO flashed = (ClientDTO) result.getFlashMap().get("clientDTO");
        assertThat(flashed).isNotNull();
        assertThat(flashed.getPasswordDTO()).isNull();
    }

    @Test
    void validRegistrationRedirectsToLoginAndStoresHash() throws Exception {
        String email = uniqueEmail();

        MvcResult result = register(email, PASSWORD);

        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/pasteleria/login");
        Client saved = repo.findByEmail(email).orElseThrow();
        assertThat(saved.getPassword()).isNotEqualTo(PASSWORD);
    }

    @Test
    void correctLoginRedirectsToHome() throws Exception {
        String email = uniqueEmail();
        register(email, PASSWORD);

        MvcResult result = login(email, PASSWORD);

        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/pasteleria");
    }

    @Test
    void wrongPasswordRedirectsToLoginWithGenericError() throws Exception {
        String email = uniqueEmail();
        register(email, PASSWORD);

        assertGenericLoginError(email, "Wrong1234!");
    }

    @Test
    void unknownEmailRedirectsToLoginWithGenericError() throws Exception {
        assertGenericLoginError(uniqueEmail(), PASSWORD);
    }

    @Test
    void passwordOf73BytesRedirectsToLoginWithGenericError() throws Exception {
        String email = uniqueEmail();
        register(email, PASSWORD);

        assertGenericLoginError(email, "a".repeat(73));
    }

    // The flash saved by the security failure handler is not exposed by MvcResult.getFlashMap()
    // (it is null: saved outside the DispatcherServlet), so it is read from the next GET.
    private void assertGenericLoginError(String email, String password) throws Exception {
        MockHttpSession session = new MockHttpSession();
        MvcResult result = login(session, email, password);

        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/pasteleria/login");
        mockMvc.perform(get("/pasteleria/login").session(session))
                .andExpect(model().attribute("loginError", LOGIN_ERROR));
    }

    @Test
    void outputNeverContainsPasswordNorHash(CapturedOutput output) throws Exception {
        String email = uniqueEmail();
        String newPassword = "Nueva5678#";

        register(email, PASSWORD);
        register(email, "weak");
        login(email, PASSWORD);
        login(email, "Wrong1234!");
        login(email, "a".repeat(73));

        Client saved = repo.findByEmail(email).orElseThrow();
        String hash = saved.getPassword();
        String updateBody = "{\"usernameDTO\":\"Ana\",\"surnameDTO\":\"Perez\",\"addressDTO\":\"Calle 123\","
                + "\"cityDTO\":\"Cordoba\",\"phoneDTO\":\"15500300\",\"emailDTO\":\"" + email
                + "\",\"passwordDTO\":\"" + newPassword + "\"}";
        mockMvc.perform(put("/api/pasteleria/client/" + saved.getIdClient()).with(com.pasteleriaPri.Pasteleria.support.TestAuth.admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .characterEncoding(StandardCharsets.UTF_8)
                        .content(updateBody)
                        .with(csrf().asHeader()))
                .andExpect(status().isOk());

        assertThat(output.getAll())
                .doesNotContain(PASSWORD)
                .doesNotContain(newPassword)
                .doesNotContain("Wrong1234!")
                .doesNotContain(hash)
                .doesNotContain(repo.findByEmail(email).orElseThrow().getPassword());
    }
}
