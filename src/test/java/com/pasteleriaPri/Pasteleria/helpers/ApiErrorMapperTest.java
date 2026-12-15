package com.pasteleriaPri.Pasteleria.helpers;

import com.pasteleriaPri.Pasteleria.dto.ApiErrorDTO;
import com.pasteleriaPri.Pasteleria.exception.DuplicateEmailException;
import com.pasteleriaPri.Pasteleria.exception.ForbiddenException;
import com.pasteleriaPri.Pasteleria.exception.HasDependenciesException;
import com.pasteleriaPri.Pasteleria.exception.InvalidClientDataException;
import com.pasteleriaPri.Pasteleria.exception.InvalidOrderDataException;
import com.pasteleriaPri.Pasteleria.exception.NotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.web.csrf.DefaultCsrfToken;
import org.springframework.security.web.csrf.InvalidCsrfTokenException;
import org.springframework.security.web.csrf.MissingCsrfTokenException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ApiErrorMapperTest {

    private static final String PATH = "/api/pasteleria/client/7";

    private static void assertError(ApiErrorDTO dto, int status, String error, String message) {
        assertEquals(status, dto.getStatus());
        assertEquals(error, dto.getError());
        assertEquals(message, dto.getMessage());
        assertEquals(PATH, dto.getPath());
    }

    @Test
    void authenticationExceptionMapsTo401() {
        assertError(ApiErrorMapper.map(new InsufficientAuthenticationException("x"), PATH),
                401, "Unauthorized", "Inicia sesión para continuar.");
        assertError(ApiErrorMapper.map(new BadCredentialsException("x"), PATH),
                401, "Unauthorized", "Inicia sesión para continuar.");
    }

    @Test
    void accessDeniedMapsTo403WithRoleText() {
        assertError(ApiErrorMapper.map(new AccessDeniedException("Access Denied"), PATH),
                403, "Forbidden", "No tienes permiso para realizar esta acción.");
    }

    @Test
    void csrfFailuresMapTo403WithCsrfText() {
        String csrf = "Tu sesión venció o la petición ya no es válida. Vuelve a intentarlo.";
        assertError(ApiErrorMapper.map(new InvalidCsrfTokenException(new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", "v"), "t"), PATH), 403, "Forbidden", csrf);
        assertError(ApiErrorMapper.map(new MissingCsrfTokenException("t"), PATH), 403, "Forbidden", csrf);
    }

    @Test
    void notFoundMapsTo404WithFixedText() {
        assertError(ApiErrorMapper.map(new NotFoundException("Client not found"), PATH),
                404, "Not Found", "No se encontró el recurso pedido.");
    }

    @Test
    void invalidClientDataMapsTo400WithItsOwnMessage() {
        assertError(ApiErrorMapper.map(new InvalidClientDataException("El nombre es obligatorio."), PATH),
                400, "Bad Request", "El nombre es obligatorio.");
    }

    @Test
    void duplicateEmailMapsTo409() {
        assertError(ApiErrorMapper.map(new DuplicateEmailException("Ya existe una cuenta con ese email"), PATH),
                409, "Conflict", "Ya existe una cuenta con ese email");
    }

    @Test
    void hasDependenciesMapsTo409WithFixedText() {
        assertError(ApiErrorMapper.map(new HasDependenciesException("internal detail"), PATH),
                409, "Conflict", "No se puede borrar porque tiene datos asociados.");
    }

    @Test
    void invalidOrderDataMapsTo400() {
        assertError(ApiErrorMapper.map(new InvalidOrderDataException("Sin lineas"), PATH),
                400, "Bad Request", "Sin lineas");
    }

    @Test
    void forbiddenMapsTo403() {
        assertError(ApiErrorMapper.map(new ForbiddenException("x"), PATH),
                403, "Forbidden", "No tienes permiso para realizar esta acción.");
    }

    @Test
    void genuineNullPointerExceptionIsA500NotA404AndLeaksNothing() {
        ApiErrorDTO dto = ApiErrorMapper.map(new NullPointerException("secret detail"), PATH);

        assertError(dto, 500, "Internal Server Error", "Ocurrió un error inesperado. Inténtalo de nuevo más tarde.");
        assertFalse(dto.getMessage().contains("secret"));
    }

    @Test
    void methodNotSupportedMapsTo405() {
        assertError(ApiErrorMapper.map(new HttpRequestMethodNotSupportedException("DELETE"), PATH),
                405, "Method Not Allowed", "Método no permitido para esta ruta.");
    }

    @Test
    void mediaTypeNotSupportedMapsTo415() {
        assertError(ApiErrorMapper.map(new HttpMediaTypeNotSupportedException("text/plain"), PATH),
                415, "Unsupported Media Type", "Tipo de contenido no soportado.");
    }

    @Test
    void noResourceMapsTo404() {
        assertError(ApiErrorMapper.map(new NoResourceFoundException(HttpMethod.GET, PATH, "x"), PATH),
                404, "Not Found", "No se encontró el recurso pedido.");
    }

    @Test
    void unknownExceptionMapsTo500() {
        assertEquals(500, ApiErrorMapper.map(new IllegalStateException("boom"), PATH).getStatus());
    }
}
