package com.pasteleriaPri.Pasteleria.config;

import com.pasteleriaPri.Pasteleria.config.RouteAccess.Level;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;

import static org.assertj.core.api.Assertions.assertThat;

class RouteAccessTest {

    private final RouteAccess access = new RouteAccess();

    private static MockHttpServletRequest request(String method, String path) {
        return new MockHttpServletRequest(method, path);
    }

    private static Authentication user(String role) {
        return new UsernamePasswordAuthenticationToken("u", null, AuthorityUtils.createAuthorityList(role));
    }

    private static Authentication anonymous() {
        return new AnonymousAuthenticationToken("k", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS"));
    }

    @ParameterizedTest
    @CsvSource({
            "GET,/pasteleria/admin,ADMIN", "POST,/pasteleria/admin/product,ADMIN",
            "GET,/pasteleria/admin/xyz,ADMIN", "DELETE,/api/pasteleria/admin/product/1,ADMIN",
            "GET,/api/pasteleria/admin,ADMIN",
            "GET,/api/pasteleria/cart/items/1/increment,PUBLIC", "POST,/api/pasteleria/cart/items/1/increment,PUBLIC",
            "GET,/api/pasteleria/csrf,PUBLIC", "POST,/api/pasteleria/csrf,PUBLIC", "PUT,/api/pasteleria/csrf,PUBLIC",
            "PATCH,/api/pasteleria/csrf,PUBLIC", "DELETE,/api/pasteleria/csrf,PUBLIC",
            "HEAD,/api/pasteleria/csrf,PUBLIC", "GET,/api/pasteleria/csrf/x,AUTHENTICATED",
            "GET,/api/pasteleria/product,PUBLIC", "GET,/api/pasteleria/product/7,PUBLIC",
            "GET,/api/pasteleria/product/type/3,PUBLIC", "GET,/api/pasteleria/product/price,PUBLIC",
            "GET,/api/pasteleria/productType,PUBLIC", "GET,/api/pasteleria/productType/2,PUBLIC",
            "GET,/api/pasteleria/productBox,PUBLIC", "GET,/api/pasteleria/productBox/2,PUBLIC",
            "GET,/api/pasteleria/productBox/type/FOO,PUBLIC", "GET,/api/pasteleria/productBox/size/FOO,PUBLIC",
            "POST,/api/pasteleria/client/create,PUBLIC", "POST,/api/pasteleria/order/create,PUBLIC",
            "POST,/api/pasteleria/product/create,ADMIN", "PUT,/api/pasteleria/product/1,ADMIN",
            "DELETE,/api/pasteleria/product/1,ADMIN", "POST,/api/pasteleria/productType/create,ADMIN",
            "PATCH,/api/pasteleria/productBox/1,ADMIN", "DELETE,/api/pasteleria/productBox/1,ADMIN",
            "GET,/api/pasteleria/order,ADMIN", "GET,/api/pasteleria/client,ADMIN",
            "GET,/api/pasteleria/order/5,CLIENT_OR_ADMIN", "GET,/api/pasteleria/order/client/5,CLIENT_OR_ADMIN",
            "GET,/api/pasteleria/client/5,CLIENT_OR_ADMIN", "PUT,/api/pasteleria/client/5,CLIENT_OR_ADMIN",
            "DELETE,/api/pasteleria/order/5,ADMIN", "PATCH,/api/pasteleria/order/5/state,ADMIN",
            "DELETE,/api/pasteleria/client/5,ADMIN",
            "HEAD,/api/pasteleria/product,PUBLIC", "OPTIONS,/api/pasteleria/product,AUTHENTICATED",
            "HEAD,/api/pasteleria/client/5,CLIENT_OR_ADMIN", "OPTIONS,/api/pasteleria/order/create,AUTHENTICATED",
            "HEAD,/api/pasteleria/client,ADMIN", "HEAD,/api/pasteleria/order,ADMIN",
            "HEAD,/api/pasteleria/order/5,CLIENT_OR_ADMIN", "HEAD,/api/pasteleria/order/client/5,CLIENT_OR_ADMIN",
            "HEAD,/pasteleria/admin/order,ADMIN", "HEAD,/pasteleria/product,PUBLIC", "HEAD,/pasteleria/client,AUTHENTICATED",
            "OPTIONS,/api/pasteleria/client,AUTHENTICATED", "OPTIONS,/pasteleria/product,AUTHENTICATED",
            "POST,/api/pasteleria/order,AUTHENTICATED", "GET,/api/pasteleria/test-unlisted,AUTHENTICATED",
            "GET,/api/pasteleria/email,AUTHENTICATED", "POST,/api/pasteleria/client/5,AUTHENTICATED",
            "GET,/api/pasteleria/client/create,CLIENT_OR_ADMIN",
            "GET,/,PUBLIC", "GET,/pasteleria,PUBLIC", "POST,/pasteleria,AUTHENTICATED",
            "POST,/pasteleria/contact,PUBLIC", "GET,/pasteleria/contact,AUTHENTICATED",
            "GET,/pasteleria/product,PUBLIC", "GET,/pasteleria/product/7,PUBLIC", "POST,/pasteleria/product,AUTHENTICATED",
            "GET,/pasteleria/cart,PUBLIC", "POST,/pasteleria/cart/add,PUBLIC", "POST,/pasteleria/cart/3/remove,PUBLIC",
            "GET,/pasteleria/checkout,PUBLIC", "POST,/pasteleria/checkout,PUBLIC", "GET,/pasteleria/checkout/confirmation,PUBLIC",
            "GET,/pasteleria/client/new,PUBLIC", "POST,/pasteleria/client,PUBLIC", "GET,/pasteleria/client,AUTHENTICATED",
            "GET,/pasteleria/login,PUBLIC", "POST,/pasteleria/login,PUBLIC", "PUT,/pasteleria/login,AUTHENTICATED",
            "GET,/pasteleria/password/forgot,PUBLIC", "POST,/pasteleria/password/forgot,PUBLIC",
            "HEAD,/pasteleria/password/forgot,PUBLIC", "PUT,/pasteleria/password/forgot,AUTHENTICATED",
            "GET,/pasteleria/password/reset,PUBLIC", "POST,/pasteleria/password/reset,PUBLIC",
            "HEAD,/pasteleria/password/reset,PUBLIC", "PUT,/pasteleria/password/reset,AUTHENTICATED",
            "POST,/pasteleria/logout,PUBLIC", "GET,/pasteleria/logout,PUBLIC",
            "GET,/css/base.css,PUBLIC", "GET,/js/cart.js,PUBLIC", "GET,/images/a.png,PUBLIC", "GET,/uploads/a.png,PUBLIC",
            "GET,/error,PUBLIC", "GET,/favicon.ico,PUBLIC",
            "GET,/pasteleria/,AUTHENTICATED", "GET,/pasteleria/x,AUTHENTICATED", "GET,/pasteleria/error/forbidden,PUBLIC", "POST,/pasteleria/error/forbidden,PUBLIC",
            "GET,/h2-console,AUTHENTICATED", "GET,/h2-console/login.do,AUTHENTICATED", "GET,/otra-ruta,AUTHENTICATED"})
    void levelFollowsTheRouteMatrix(String method, String path, Level expected) {
        assertThat(access.levelFor(request(method, path))).as(method + " " + path).isEqualTo(expected);
    }

    @Test
    void adminPatternAlsoMatchesTheBareAdminPath() {
        assertThat(access.levelFor(request("GET", "/pasteleria/admin"))).isEqualTo(Level.ADMIN);
    }

    @Test
    void publicIsGrantedToEveryone() {
        MockHttpServletRequest r = request("GET", "/pasteleria/cart");
        assertThat(access.isGranted(r, null)).isTrue();
        assertThat(access.isGranted(r, anonymous())).isTrue();
    }

    @Test
    void authenticatedNeedsARealSession() {
        MockHttpServletRequest r = request("GET", "/pasteleria/x");
        assertThat(access.isGranted(r, null)).isFalse();
        assertThat(access.isGranted(r, anonymous())).isFalse();
        assertThat(access.isGranted(r, user("ROLE_CLIENT"))).isTrue();
        assertThat(access.isGranted(r, user("ROLE_ADMIN"))).isTrue();
    }

    @Test
    void clientOrAdminNeedsOneOfTheTwoRoles() {
        MockHttpServletRequest r = request("GET", "/api/pasteleria/client/5");
        assertThat(access.isGranted(r, null)).isFalse();
        assertThat(access.isGranted(r, anonymous())).isFalse();
        assertThat(access.isGranted(r, noRole())).isFalse();
        assertThat(access.isGranted(r, user("ROLE_CLIENT"))).isTrue();
        assertThat(access.isGranted(r, user("ROLE_ADMIN"))).isTrue();
    }

    // V10: an account without role is authenticated, with no authority at all.
    @Test
    void noRoleIsAuthenticatedButHasNoRole() {
        MockHttpServletRequest unlisted = request("GET", "/api/pasteleria/test-unlisted");
        MockHttpServletRequest catalog = request("GET", "/api/pasteleria/product");
        MockHttpServletRequest admin = request("GET", "/api/pasteleria/client");
        assertThat(new org.springframework.security.authentication.AuthenticationTrustResolverImpl()
                .isAuthenticated(noRole())).isTrue();
        assertThat(access.isGranted(unlisted, noRole())).isTrue();
        assertThat(access.isGranted(catalog, noRole())).isTrue();
        assertThat(access.isGranted(admin, noRole())).isFalse();
    }

    @Test
    void guestCannotUseUnlistedOrHeadRoutes() {
        assertThat(access.isGranted(request("HEAD", "/api/pasteleria/client"), null)).isFalse();
        assertThat(access.isGranted(request("HEAD", "/api/pasteleria/client"), user("ROLE_CLIENT"))).isFalse();
        assertThat(access.isGranted(request("HEAD", "/api/pasteleria/client"), noRole())).isFalse();
        assertThat(access.isGranted(request("HEAD", "/api/pasteleria/client"), user("ROLE_ADMIN"))).isTrue();
        assertThat(access.isGranted(request("OPTIONS", "/api/pasteleria/product"), null)).isFalse();
        assertThat(access.isGranted(request("GET", "/api/pasteleria/test-unlisted"), null)).isFalse();
    }

    private static Authentication noRole() {
        return UsernamePasswordAuthenticationToken.authenticated("u", null, java.util.List.of());
    }

    @Test
    void adminNeedsRoleAdmin() {
        MockHttpServletRequest r = request("GET", "/pasteleria/admin/order");
        assertThat(access.isGranted(r, null)).isFalse();
        assertThat(access.isGranted(r, anonymous())).isFalse();
        assertThat(access.isGranted(r, user("ROLE_CLIENT"))).isFalse();
        assertThat(access.isGranted(r, user("ROLE_ADMIN"))).isTrue();
    }
}
