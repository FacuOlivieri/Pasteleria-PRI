package com.pasteleriaPri.Pasteleria.controller.rest;

import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import com.pasteleriaPri.Pasteleria.support.TestAuth;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.List;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

/** Single error format of the REST controllers (spec 004, RF-18, RF-20, RF-32, RNF-2). */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
@Import(ApiErrorFormatIntTest.BoomController.class)
class ApiErrorFormatIntTest {

    private static final String BASE = "/api/pasteleria";
    private static final String NOT_FOUND = "No se encontró el recurso pedido.";

    /** Test-only route: a genuine NullPointerException must be a 500, never a 404. */
    @RestController
    static class BoomController {
        @GetMapping("/api/pasteleria/cart/test-boom")
        String boom() {
            throw new NullPointerException("internal detail: table PRODUCT");
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ClientRepository clientRepository;

    private JsonNode expectError(ResultActions result, int status, String error, String message, String path)
            throws Exception {
        result.andExpect(status().is(status)).andExpect(content().contentType(MediaType.APPLICATION_JSON));
        String raw = result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode json = objectMapper.readTree(raw);

        assertThat(fieldNames(json)).containsExactly("error", "message", "path", "status");
        assertThat(json.get("status").asInt()).isEqualTo(status);
        assertThat(json.get("error").asString()).isEqualTo(error);
        assertThat(json.get("message").asString()).isEqualTo(message);
        assertThat(json.get("path").asString()).isEqualTo(path);
        assertThat(raw).doesNotContain("trace").doesNotContain("Exception").doesNotContain("com.pasteleriaPri")
                .doesNotContain("PRODUCT").doesNotContain("org.springframework");
        return json;
    }

    private static List<String> fieldNames(JsonNode json) {
        TreeSet<String> names = new TreeSet<>();
        Iterator<String> it = json.propertyNames().iterator();
        it.forEachRemaining(names::add);
        return List.copyOf(names);
    }

    private ResultActions perform(RequestBuilder request) throws Exception {
        return mockMvc.perform(request);
    }

    @Test
    void unknownProductIs404InTheUniqueFormat() throws Exception {
        expectError(perform(get(BASE + "/product/999999")), 404, "Not Found", NOT_FOUND, BASE + "/product/999999");
    }

    @Test
    void unknownClientIs404InTheUniqueFormat() throws Exception {
        expectError(perform(get(BASE + "/client/999999").with(TestAuth.admin())), 404, "Not Found", NOT_FOUND, BASE + "/client/999999");
    }

    @Test
    void emptyClientListIs404InTheUniqueFormat() throws Exception {
        clientRepository.deleteAll();
        expectError(perform(get(BASE + "/client").with(TestAuth.admin())), 404, "Not Found", NOT_FOUND, BASE + "/client");
    }

    @Test
    void nonNumericIdIs400() throws Exception {
        expectError(perform(get(BASE + "/product/abc")), 400, "Bad Request",
                "El identificador no es válido.", BASE + "/product/abc");
    }

    @Test
    void malformedJsonIs400() throws Exception {
        expectError(perform(post(BASE + "/client/create").contentType(MediaType.APPLICATION_JSON).content("{ not json").with(csrf().asHeader())),
                400, "Bad Request", "La petición no tiene un formato válido.", BASE + "/client/create");
    }

    @Test
    void invalidOrderStateIs400() throws Exception {
        expectError(perform(patch(BASE + "/order/1/state").param("orderState", "foo").with(TestAuth.admin()).with(csrf().asHeader())),
                400, "Bad Request", "El estado indicado no es válido.", BASE + "/order/1/state");
    }

    @Test
    void invalidOrMissingParametersAreGeneric400() throws Exception {
        String generic = "Algún dato de la petición no es válido.";
        expectError(perform(get(BASE + "/product/price").param("minPrice", "x").param("maxPrice", "1")),
                400, "Bad Request", generic, BASE + "/product/price");
        expectError(perform(get(BASE + "/product/price")), 400, "Bad Request", generic, BASE + "/product/price");
        expectError(perform(get(BASE + "/productBox/type/FOO")), 400, "Bad Request", generic,
                BASE + "/productBox/type/FOO");
        expectError(perform(get(BASE + "/productBox/size/FOO")), 400, "Bad Request", generic,
                BASE + "/productBox/size/FOO");
    }

    @Test
    void genuineNullPointerIs500WithFixedText() throws Exception {
        expectError(perform(get(BASE + "/cart/test-boom")), 500, "Internal Server Error",
                "Ocurrió un error inesperado. Inténtalo de nuevo más tarde.", BASE + "/cart/test-boom");
    }

    @Test
    void unsupportedMethodOnAnApiRouteIs405Json() throws Exception {
        expectError(perform(delete(BASE + "/product").with(TestAuth.admin()).with(csrf().asHeader())), 405, "Method Not Allowed",
                "Método no permitido para esta ruta.", BASE + "/product");
    }

    @Test
    void unsupportedContentTypeIs415Json() throws Exception {
        expectError(perform(post(BASE + "/client/create").contentType(MediaType.TEXT_PLAIN).content("x")
                .with(csrf().asHeader())), 415, "Unsupported Media Type",
                "Tipo de contenido no soportado.", BASE + "/client/create");
    }

    @Test
    void unknownApiRouteIs404Json() throws Exception {
        expectError(perform(get(BASE + "/no-existe").with(TestAuth.client())), 404, "Not Found", NOT_FOUND, BASE + "/no-existe");
    }

    @Test
    void webLogoutByGetStays405AndUnknownWebRouteIsNotJson() throws Exception {
        mockMvc.perform(get("/pasteleria/logout").with(TestAuth.client())).andExpect(status().isMethodNotAllowed());
        var response = mockMvc.perform(get("/pasteleria/inexistente").with(TestAuth.client())).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(String.valueOf(response.getContentType())).doesNotContain("json");
    }
}
