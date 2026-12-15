package com.pasteleriaPri.Pasteleria.controller.rest;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderLineRequestDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderRequestDTO;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import java.util.List;
import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.exception.NotFoundException;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
public class ClientControllerIntTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ClientRepository repo;

    @Autowired
    private ProductRepository productRepo;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void createClient() throws Exception {
        ClientDTO clientDTO = ClientDTO.builder()
                .usernameDTO("Facu")
                .surnameDTO("Lopez")
                .addressDTO("Jujuy 3030")
                .cityDTO("San Justo")
                .phoneDTO("15500300")
                .emailDTO("facu@gmail.com")
                .passwordDTO("Abcd1234!")
                .ordersDTO(null)
                .build();



        MvcResult mvcResult = mockMvc.perform(
                post("/api/pasteleria/client/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .characterEncoding(StandardCharsets.UTF_8)
                        .content(objectMapper.writeValueAsString(clientDTO))
                        .with(csrf().asHeader())
        )
                .andExpect(status().isCreated())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andReturn();


        Client clientInBD = repo.findAll().stream()
                .filter(client -> "Facu".equals(client.getUsername()))
                .filter(client -> "Lopez".equals(client.getSurname()))
                .filter(client -> "Jujuy 3030".equals(client.getAddress()))
                .filter(client -> "facu@gmail.com".equals(client.getEmail()))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("CLIENT NOT FOUND"));



        assertThat(clientInBD.getIdClient()).isNotNull();
        assertThat(clientInBD.getUsername()).isEqualTo("Facu");
        assertThat(clientInBD.getSurname()).isEqualTo("Lopez");
        assertThat(clientInBD.getAddress()).isEqualTo("Jujuy 3030");
        assertThat(clientInBD.getCity()).isEqualTo("San Justo");
        assertThat(clientInBD.getPhone()).isEqualTo("15500300");
        assertThat(clientInBD.getEmail()).isEqualTo("facu@gmail.com");

    }

    private static final String TOO_WEAK = "La contraseña debe tener al menos 8 caracteres e incluir una mayúscula, una minúscula, un número y un carácter especial.";
    private static final String TOO_LONG = "La contraseña es demasiado larga (máximo 72 caracteres sin acentos).";
    private static final String NAME_REQUIRED = "El nombre es obligatorio.";
    private static final String DUPLICATE = "Ya existe una cuenta con ese email";

    private ClientDTO validClient(String email, String password) {
        return ClientDTO.builder()
                .usernameDTO("Ana")
                .surnameDTO("Perez")
                .addressDTO("Calle 123")
                .cityDTO("Cordoba")
                .phoneDTO("15500300")
                .emailDTO(email)
                .passwordDTO(password)
                .build();
    }

    private ResultActions register(ClientDTO dto) throws Exception {
        return mockMvc.perform(post("/api/pasteleria/client/create")
                .contentType(MediaType.APPLICATION_JSON)
                .characterEncoding(StandardCharsets.UTF_8)
                .content(objectMapper.writeValueAsString(dto))
                .with(csrf().asHeader()));
    }

    private String body(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    void registerStoresHashAndNeverReturnsPasswordOrHash() throws Exception {
        String email = "hash-ok@test.com";
        String raw = "Abcd1234!";

        ResultActions result = register(validClient(email, raw)).andExpect(status().isCreated());

        Client stored = repo.findAll().stream()
                .filter(c -> email.equals(c.getEmail())).findFirst().orElseThrow();
        assertThat(stored.getPassword()).isNotEqualTo(raw);
        assertThat(passwordEncoder.matches(raw, stored.getPassword())).isTrue();
        assertThat(body(result)).doesNotContain(raw).doesNotContain(stored.getPassword());
    }

    @Test
    void registerWeakPasswordReturns400() throws Exception {
        ResultActions result = register(validClient("weak@test.com", "abc"))
                .andExpect(status().isBadRequest());
        assertThat(body(result)).contains(TOO_WEAK);
    }

    @Test
    void registerPasswordOver72BytesReturns400() throws Exception {
        ResultActions result = register(validClient("long@test.com", "Aa1!" + "a".repeat(69)))
                .andExpect(status().isBadRequest());
        assertThat(body(result)).contains(TOO_LONG);
    }

    @Test
    void registerBlankNameAndWeakPasswordReturnsOne400WithBothMessages() throws Exception {
        ClientDTO dto = validClient("both@test.com", "abc");
        dto.setUsernameDTO("  ");
        ResultActions result = register(dto).andExpect(status().isBadRequest());
        assertThat(body(result)).contains(NAME_REQUIRED).contains(TOO_WEAK);
    }

    @Test
    void registerDuplicateEmailReturns409() throws Exception {
        register(validClient("dup@test.com", "Abcd1234!")).andExpect(status().isCreated());
        ResultActions result = register(validClient("dup@test.com", "Abcd1234!"))
                .andExpect(status().isConflict());
        assertThat(body(result)).contains(DUPLICATE);
    }

    @Test
    void registerInvalidDataWithDuplicateEmailReturns400() throws Exception {
        register(validClient("dup2@test.com", "Abcd1234!")).andExpect(status().isCreated());
        ResultActions result = register(validClient("dup2@test.com", "abc"))
                .andExpect(status().isBadRequest());
        assertThat(body(result)).contains(TOO_WEAK).doesNotContain(DUPLICATE);
    }

    // ---- T8: update and read endpoints ----

    private static final String RAW = "Abcd1234!";

    private Client registerAndLoad(String email) throws Exception {
        register(validClient(email, RAW)).andExpect(status().isCreated());
        return repo.findByEmail(email).orElseThrow();
    }

    private ResultActions update(Long id, ClientDTO dto) throws Exception {
        return mockMvc.perform(put("/api/pasteleria/client/" + id).with(TestAuth.admin())
                .contentType(MediaType.APPLICATION_JSON)
                .characterEncoding(StandardCharsets.UTF_8)
                .content(objectMapper.writeValueAsString(dto))
                .with(csrf().asHeader()));
    }

    private ClientDTO edit(Client c, String password) {
        ClientDTO dto = validClient(c.getEmail(), password);
        dto.setUsernameDTO("Changed");
        return dto;
    }

    @Test
    void updateWithoutPasswordKeepsHashAndLoginStillWorks() throws Exception {
        String[] blanks = {null, "", "   "};
        for (int i = 0; i < blanks.length; i++) {
            String email = "keep-" + i + "@test.com";
            Client before = registerAndLoad(email);
            String hashBefore = before.getPassword();

            update(before.getIdClient(), edit(before, blanks[i])).andExpect(status().isOk());

            Client after = repo.findByEmail(email).orElseThrow();
            assertThat(after.getPassword()).isEqualTo(hashBefore);
            assertThat(passwordEncoder.matches(RAW, after.getPassword())).isTrue();
        }
    }

    @Test
    void updateWithBlankPasswordUpdatesOtherFields() throws Exception {
        Client before = registerAndLoad("fields@test.com");
        update(before.getIdClient(), edit(before, "")).andExpect(status().isOk());
        Client after = repo.findByEmail("fields@test.com").orElseThrow();
        assertThat(after.getUsername()).isEqualTo("Changed");
        assertThat(after.getPassword()).isEqualTo(before.getPassword());
    }

    @Test
    void updateWithNewValidPasswordStoresNewHash() throws Exception {
        Client before = registerAndLoad("newpass@test.com");
        String newRaw = "Zyxw9876?";
        ResultActions result = update(before.getIdClient(), edit(before, newRaw)).andExpect(status().isOk());

        Client after = repo.findByEmail("newpass@test.com").orElseThrow();
        assertThat(after.getPassword()).isNotEqualTo(before.getPassword()).isNotEqualTo(newRaw);
        assertThat(passwordEncoder.matches(newRaw, after.getPassword())).isTrue();
        assertThat(passwordEncoder.matches(RAW, after.getPassword())).isFalse();
        assertThat(body(result)).doesNotContain(newRaw).doesNotContain(after.getPassword());
    }

    @Test
    void updateWithWeakPasswordReturns400AndChangesNothing() throws Exception {
        assertRejectedUpdate("weakupd@test.com", "abc", TOO_WEAK);
    }

    @Test
    void updateWithPasswordOver72BytesReturns400AndChangesNothing() throws Exception {
        assertRejectedUpdate("longupd@test.com", "Aa1!" + "a".repeat(69), TOO_LONG);
    }

    private void assertRejectedUpdate(String email, String badPassword, String message) throws Exception {
        Client before = registerAndLoad(email);
        ResultActions result = update(before.getIdClient(), edit(before, badPassword))
                .andExpect(status().isBadRequest());
        assertThat(body(result)).contains(message);

        Client after = repo.findByEmail(email).orElseThrow();
        assertThat(after.getPassword()).isEqualTo(before.getPassword());
        assertThat(after.getUsername()).isEqualTo("Ana");
    }

    @Test
    void updateUnknownIdReturns404InTheUniqueErrorFormat() throws Exception {
        ResultActions result = update(999_999L, validClient("ghost@test.com", RAW))
                .andExpect(status().isNotFound());
        assertThat(body(result)).contains("\"status\":404").contains("No se encontró el recurso pedido.");
    }

    @Test
    void getByIdGetAllAndPutBodiesNeverContainPasswordOrHash() throws Exception {
        Client stored = registerAndLoad("leak@test.com");
        String hash = stored.getPassword();

        String one = body(mockMvc.perform(get("/api/pasteleria/client/" + stored.getIdClient()).with(TestAuth.admin()))
                .andExpect(status().isOk()));
        String all = body(mockMvc.perform(get("/api/pasteleria/client").with(TestAuth.admin())).andExpect(status().isOk()));
        String put = body(update(stored.getIdClient(), edit(stored, "")).andExpect(status().isOk()));

        for (String text : List.of(one, all, put)) {
            assertThat(text).doesNotContain(RAW).doesNotContain(hash);
        }
        assertThat(one).contains("leak@test.com");
    }

    @Test
    void orderResponsesNeverContainClientPasswordOrHash() throws Exception {
        Client client = registerAndLoad("order-leak@test.com");
        Product product = productRepo.save(Product.builder()
                .prodName("Torta").prodPrice(100.0).prodDescription("d").build());
        OrderRequestDTO request = OrderRequestDTO.builder()
                .destinationAddressDTO("Calle 1")
                .clientIdDTO(client.getIdClient())
                .recipientNameDTO("Ana")
                .recipientEmailDTO("order-leak@test.com")
                .recipientPhoneDTO("1550")
                .productDetailsDTO(List.of(OrderLineRequestDTO.builder()
                        .productIdDTO(product.getIdProduct()).quantityDTO(1).build()))
                .build();

        String created = body(mockMvc.perform(post("/api/pasteleria/order/create")
                .contentType(MediaType.APPLICATION_JSON)
                .characterEncoding(StandardCharsets.UTF_8)
                .content(objectMapper.writeValueAsString(request))
                .with(TestAuth.asClient(client))
                .with(csrf().asHeader())).andExpect(status().isCreated()));
        String list = body(mockMvc.perform(get("/api/pasteleria/order").with(TestAuth.admin())).andExpect(status().isOk()));
        String byClient = body(mockMvc.perform(get("/api/pasteleria/order/client/" + client.getIdClient()).with(TestAuth.admin()))
                .andExpect(status().isOk()));

        for (String text : List.of(created, list, byClient)) {
            assertThat(text).contains("order-leak@test.com")
                    .doesNotContain(RAW).doesNotContain(client.getPassword());
        }
    }


}
