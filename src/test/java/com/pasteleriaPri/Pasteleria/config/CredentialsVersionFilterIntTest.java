package com.pasteleriaPri.Pasteleria.config;

import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.helpers.ResetTokens;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import com.pasteleriaPri.Pasteleria.service.IEmailService;
import com.pasteleriaPri.Pasteleria.service.IPasswordResetService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** Changing the password closes every open session of that account (spec 010, RF-16). */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
class CredentialsVersionFilterIntTest {

    private static final String HOME = "/pasteleria";
    private static final String PRIVATE_PAGE = "/pasteleria/not-listed";
    private static final String OLD_PASSWORD = "Abcd1234!";
    private static final String NEW_PASSWORD = "Nueva5678#";

    @Autowired private MockMvc mockMvc;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private IPasswordResetService passwordResetService;
    @MockitoBean private IEmailService emailService;
    @MockitoSpyBean private ClientRepository clientRepository;

    private Client ana;
    private Client beto;

    @BeforeEach
    void setUp() {
        ana = saveClient("Ana");
        beto = saveClient("Beto");
    }

    // The database is shared: an account left with a raised version could sign out another test's fake session.
    @AfterEach
    void cleanUp() {
        List.of(ana, beto).forEach(c -> clientRepository.deleteById(c.getIdClient()));
    }

    private Client saveClient(String name) {
        return clientRepository.save(Client.builder().username(name).surname("S").address("A").city("C").phone("1")
                .email(UUID.randomUUID() + "@test.com").password(passwordEncoder.encode(OLD_PASSWORD))
                .role(ClientRole.CLIENT).build());
    }

    private MockHttpSession signIn(Client who, String password) throws Exception {
        MockHttpSession session = new MockHttpSession();
        run(post("/pasteleria/login").with(csrf()).session(session)
                .param("emailDTO", who.getEmail()).param("passwordDTO", password));
        return session;
    }

    private void changePassword(Client who) {
        String token = ResetTokens.newToken();
        clientRepository.issueResetToken(who.getIdClient(), ResetTokens.hash(token), Instant.now());
        assertThat(passwordResetService.resetPassword(token, NEW_PASSWORD, NEW_PASSWORD)).isTrue();
    }

    private MockHttpServletResponse run(RequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn().getResponse();
    }

    private String home(MockHttpSession session) throws Exception {
        return run(get(HOME).session(session)).getContentAsString(StandardCharsets.UTF_8);
    }

    private int ownRecord(Client who, MockHttpSession session) throws Exception {
        return run(get("/api/pasteleria/client/" + who.getIdClient()).session(session)).getStatus();
    }

    @Test
    void everyOpenSessionOfTheAccountBecomesAGuestOnWebAndApi() throws Exception {
        MockHttpSession first = signIn(ana, OLD_PASSWORD);
        MockHttpSession second = signIn(ana, OLD_PASSWORD);
        MockHttpSession other = signIn(beto, OLD_PASSWORD);
        assertThat(home(first)).contains("Hola, Ana");
        assertThat(ownRecord(ana, second)).isEqualTo(200);

        changePassword(ana);

        // First one notices on the web, second one on the API.
        assertThat(home(first)).doesNotContain("Hola, Ana");
        assertThat(first.isInvalid()).isTrue();
        assertThat(ownRecord(ana, first)).isEqualTo(401);
        assertThat(run(get(PRIVATE_PAGE).session(first)).getRedirectedUrl()).contains("/pasteleria/login");

        assertThat(ownRecord(ana, second)).isEqualTo(401);
        assertThat(second.isInvalid()).isTrue();
        assertThat(home(second)).doesNotContain("Hola, Ana");

        assertThat(home(other)).contains("Hola, Beto");
        assertThat(ownRecord(beto, other)).isEqualTo(200);
    }

    @Test
    void aStaleSessionWritingToTheApiGets401AndNotACsrfError() throws Exception {
        MockHttpSession session = signIn(ana, OLD_PASSWORD);
        changePassword(ana);

        MockHttpServletResponse response = run(put("/api/pasteleria/client/" + ana.getIdClient()).session(session)
                .contentType("application/json").content("{}"));

        assertThat(response.getStatus()).isEqualTo(401);
    }

    @Test
    void theSessionStartedAfterTheChangeStaysOpen() throws Exception {
        changePassword(ana);

        MockHttpSession session = signIn(ana, NEW_PASSWORD);

        assertThat(home(session)).contains("Hola, Ana");
        assertThat(ownRecord(ana, session)).isEqualTo(200);
        assertThat(session.isInvalid()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/css/styles.css", "/js/app.js", "/images/logo.png", "/uploads/photo.png", "/favicon.ico"})
    void staticFilesDoNotQueryTheDatabase(String path) throws Exception {
        MockHttpSession session = signIn(ana, OLD_PASSWORD);
        clearInvocations(clientRepository);

        run(get(path).session(session));
        run(get("/tienda" + path).contextPath("/tienda").session(session));

        verify(clientRepository, never()).findCredentialsVersion(any());
    }

    @Test
    void aSignedInPageQueriesTheVersionOnceAndAGuestNever() throws Exception {
        MockHttpSession session = signIn(ana, OLD_PASSWORD);
        clearInvocations(clientRepository);

        run(get(HOME));
        verify(clientRepository, never()).findCredentialsVersion(any());

        run(get(HOME).session(session));
        verify(clientRepository).findCredentialsVersion(ana.getIdClient());
    }
}
