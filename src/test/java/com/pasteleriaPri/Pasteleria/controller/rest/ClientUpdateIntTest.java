package com.pasteleriaPri.Pasteleria.controller.rest;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import com.pasteleriaPri.Pasteleria.support.TestAuth;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** PUT /api/pasteleria/client/{id}: full profile data, never password or role (spec 004 T8). */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
class ClientUpdateIntTest {

    private static final String RAW = "Abcd1234!";
    private static final String DUPLICATE = "Ya existe una cuenta con ese email";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ClientRepository repo;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private PasswordEncoder passwordEncoder;

    // The caller: a CLIENT acting on its own row, or an ADMIN acting on someone else's.
    private static final Function<Client, RequestPostProcessor> AS_SELF = TestAuth::asClient;
    private static final Function<Client, RequestPostProcessor> AS_ADMIN = c -> TestAuth.admin();

    private Client saveClient(String email, ClientRole role) {
        return repo.save(Client.builder()
                .username("Ana").surname("Perez").address("Calle 123").city("Cordoba").phone("15500300")
                .email(email).password(passwordEncoder.encode(RAW)).role(role).build());
    }

    private ClientDTO dto(String email, String password) {
        return ClientDTO.builder()
                .usernameDTO("Changed").surnameDTO("Gomez").addressDTO("Jujuy 3030").cityDTO("San Justo")
                .phoneDTO("15300200").emailDTO(email).passwordDTO(password).build();
    }

    private ResultActions update(Client target, ClientDTO dto, RequestPostProcessor caller) throws Exception {
        return mockMvc.perform(put("/api/pasteleria/client/" + target.getIdClient()).with(caller)
                .contentType(MediaType.APPLICATION_JSON)
                .characterEncoding(StandardCharsets.UTF_8)
                .content(objectMapper.writeValueAsString(dto))
                .with(csrf().asHeader()));
    }

    private String body(ResultActions r) throws Exception {
        return r.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    void clientOnSelfWithNewPasswordReturns200AndTheHashDoesNotChange() throws Exception {
        passwordIsIgnored(AS_SELF, "pw-self@test.com");
    }

    @Test
    void adminWithNewPasswordReturns200AndTheHashDoesNotChange() throws Exception {
        passwordIsIgnored(AS_ADMIN, "pw-admin@test.com");
    }

    private void passwordIsIgnored(Function<Client, RequestPostProcessor> caller, String email) throws Exception {
        Client before = saveClient(email, ClientRole.CLIENT);
        for (String password : new String[]{"Zyxw9876?", "weak", "Aa1!" + "x".repeat(69), "", null}) {
            ResultActions result = update(before, dto(email, password), caller.apply(before)).andExpect(status().isOk());

            Client after = repo.findById(before.getIdClient()).orElseThrow();
            assertThat(after.getPassword()).isEqualTo(before.getPassword());
            assertThat(after.getUsername()).isEqualTo("Changed");
            assertThat(body(result)).contains("\"passwordDTO\":null").doesNotContain(before.getPassword());
        }
    }

    @Test
    void clientOnSelfMissingFieldsReturns400AndNothingChanges() throws Exception {
        missingFields(AS_SELF, "miss-self@test.com");
    }

    @Test
    void adminMissingFieldsReturns400AndNothingChanges() throws Exception {
        missingFields(AS_ADMIN, "miss-admin@test.com");
    }

    private void missingFields(Function<Client, RequestPostProcessor> caller, String email) throws Exception {
        Client before = saveClient(email, ClientRole.CLIENT);
        ClientDTO bad = dto(email, null);
        bad.setPhoneDTO("  ");

        ResultActions result = update(before, bad, caller.apply(before)).andExpect(status().isBadRequest());

        assertThat(body(result)).contains("El teléfono es obligatorio.");
        Client after = repo.findById(before.getIdClient()).orElseThrow();
        assertThat(after.getUsername()).isEqualTo("Ana");
        assertThat(after.getPhone()).isEqualTo("15500300");
    }

    @Test
    void clientOnSelfWithAnotherAccountsEmailReturns409() throws Exception {
        anotherAccountsEmail(AS_SELF, "dup-self@test.com");
    }

    @Test
    void adminWithAnotherAccountsEmailReturns409() throws Exception {
        anotherAccountsEmail(AS_ADMIN, "dup-admin@test.com");
    }

    private void anotherAccountsEmail(Function<Client, RequestPostProcessor> caller, String prefix) throws Exception {
        Client mine = saveClient("mine-" + prefix, ClientRole.CLIENT);
        saveClient(prefix, ClientRole.CLIENT);

        ResultActions result = update(mine, dto(prefix, null), caller.apply(mine)).andExpect(status().isConflict());

        assertThat(body(result)).contains(DUPLICATE);
        assertThat(repo.findById(mine.getIdClient()).orElseThrow().getUsername()).isEqualTo("Ana");
    }

    @Test
    void clientOnSelfWithOwnEmailReturns200() throws Exception {
        ownEmail(AS_SELF, "own-self@test.com");
    }

    @Test
    void adminWithOwnEmailReturns200() throws Exception {
        ownEmail(AS_ADMIN, "own-admin@test.com");
    }

    private void ownEmail(Function<Client, RequestPostProcessor> caller, String email) throws Exception {
        Client mine = saveClient(email, ClientRole.CLIENT);

        update(mine, dto(email, null), caller.apply(mine)).andExpect(status().isOk());

        assertThat(repo.findById(mine.getIdClient()).orElseThrow().getUsername()).isEqualTo("Changed");
    }

    @Test
    void invalidDataAndAnotherAccountsEmailAtOnceReturns400() throws Exception {
        Client mine = saveClient("both-mine@test.com", ClientRole.CLIENT);
        saveClient("both-taken@test.com", ClientRole.CLIENT);
        ClientDTO bad = dto("both-taken@test.com", null);
        bad.setUsernameDTO("");

        ResultActions result = update(mine, bad, TestAuth.asClient(mine)).andExpect(status().isBadRequest());

        assertThat(body(result)).contains("El nombre es obligatorio.").doesNotContain(DUPLICATE);
    }

    @Test
    void roleInTheBodyIsIgnoredForAClientOnSelf() throws Exception {
        Client mine = saveClient("role-self@test.com", ClientRole.CLIENT);
        ClientDTO body = dto("role-self@test.com", null);
        body.setRoleDTO(ClientRole.ADMIN);

        ResultActions result = update(mine, body, TestAuth.asClient(mine)).andExpect(status().isOk());

        assertThat(repo.findById(mine.getIdClient()).orElseThrow().getRole()).isEqualTo(ClientRole.CLIENT);
        assertThat(body(result)).contains("\"roleDTO\":\"CLIENT\"");
    }

    @Test
    void roleInTheBodyIsIgnoredForAnAdmin() throws Exception {
        Client admin = saveClient("role-admin@test.com", ClientRole.ADMIN);
        ClientDTO body = dto("role-admin@test.com", null);
        body.setRoleDTO(ClientRole.CLIENT);

        update(admin, body, TestAuth.admin()).andExpect(status().isOk());

        assertThat(repo.findById(admin.getIdClient()).orElseThrow().getRole()).isEqualTo(ClientRole.ADMIN);
    }
}
