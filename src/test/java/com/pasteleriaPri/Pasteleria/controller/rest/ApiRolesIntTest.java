package com.pasteleriaPri.Pasteleria.controller.rest;

import com.pasteleriaPri.Pasteleria.support.TestAuth;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Role matrix of the REST API (spec 004 T4, RF-1..RF-6, RF-12, RF-13). */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
@Import(ApiRolesIntTest.UnlistedController.class)
class ApiRolesIntTest {

    private static final String BASE = "/api/pasteleria";

    /** Test-only route that no rule lists: it must be closed by default. */
    @RestController
    static class UnlistedController {
        @GetMapping(BASE + "/test-unlisted")
        String unlisted() {
            return "ok";
        }
    }

    @Autowired
    private MockMvc mockMvc;

    private void expect(MockHttpServletRequestBuilder request, RequestPostProcessor who, int status) throws Exception {
        mockMvc.perform((who == null ? request : request.with(who)).with(csrf().asHeader())).andExpect(status().is(status));
    }

    @Test
    void catalogReadsArePublic() throws Exception {
        for (String path : new String[]{"/product", "/productType", "/productBox", "/product/price?minPrice=1&maxPrice=2"}) {
            expect(get(BASE + path), null, 200);
            expect(get(BASE + path), TestAuth.client(), 200);
            expect(get(BASE + path), TestAuth.noRole(), 200);
        }
    }

    @Test
    void guestGets401OnProtectedAndUnlistedRoutes() throws Exception {
        expect(get(BASE + "/client"), null, 401);
        expect(get(BASE + "/order/1"), null, 401);
        expect(get(BASE + "/test-unlisted"), null, 401);
        expect(options(BASE + "/product"), null, 401);
    }

    @Test
    void clientGets403OnAdminRoutesNot404() throws Exception {
        expect(get(BASE + "/client"), TestAuth.client(), 403);
        expect(get(BASE + "/order"), TestAuth.client(), 403);
        expect(delete(BASE + "/client/1"), TestAuth.client(), 403);
        expect(post(BASE + "/product/create"), TestAuth.client(), 403);
    }

    @Test
    void adminPassesTheRoleCheck() throws Exception {
        expect(get(BASE + "/order"), TestAuth.admin(), 200);
        // Past the role check: empty client table is a 404 from the controller, not a 401/403.
        expect(get(BASE + "/client"), TestAuth.admin(), 404);
        expect(delete(BASE + "/client/999999"), TestAuth.admin(), 404);
        // Reaches the controller (400 for the missing body), so the role check let it in.
        expect(post(BASE + "/product/create"), TestAuth.admin(), 400);
    }

    @Test
    void roleLessAccountIsAuthenticatedButGets403OnClientRoutes() throws Exception {
        expect(get(BASE + "/client/1"), TestAuth.noRole(), 403);
        expect(get(BASE + "/order/client/1"), TestAuth.noRole(), 403);
        expect(get(BASE + "/product"), TestAuth.noRole(), 200);
    }

    /** HEAD is served by the GET handlers, so it must get the GET's access level (review finding B1). */
    @Test
    void headFollowsItsGet() throws Exception {
        for (String path : new String[]{"/client", "/order"}) {
            for (RequestPostProcessor who : new RequestPostProcessor[]{TestAuth.client(), TestAuth.noRole()}) {
                var response = mockMvc.perform(head(BASE + path).with(who).with(csrf().asHeader()))
                        .andExpect(status().isForbidden()).andReturn().getResponse();
                org.assertj.core.api.Assertions.assertThat(response.getContentType()).contains("application/json");
            }
            expect(head(BASE + path), null, 401);
        }
        expect(head(BASE + "/client/999999"), TestAuth.noRole(), 403);
        expect(head(BASE + "/order/1"), TestAuth.noRole(), 403);
        expect(head(BASE + "/client/1"), null, 401);
        expect(head(BASE + "/product"), null, 200);
        expect(head(BASE + "/order"), TestAuth.admin(), 200);
        expect(head(BASE + "/client"), TestAuth.admin(), 404);
        expect(head("/pasteleria/admin/product"), TestAuth.client(), 403);
        expect(options(BASE + "/client"), null, 401);
    }

    @Test
    void authenticatedUserGets404OnUnlistedRoute() throws Exception {
        expect(get(BASE + "/test-unlisted"), TestAuth.client(), 200);
        expect(get(BASE + "/no-existe"), TestAuth.client(), 404);
    }
}
