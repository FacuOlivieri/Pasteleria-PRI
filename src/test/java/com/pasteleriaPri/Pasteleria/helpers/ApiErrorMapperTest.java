package com.pasteleriaPri.Pasteleria.helpers;

import com.pasteleriaPri.Pasteleria.dto.ApiErrorDTO;
import com.pasteleriaPri.Pasteleria.exception.DuplicateEmailException;
import com.pasteleriaPri.Pasteleria.exception.ForbiddenException;
import com.pasteleriaPri.Pasteleria.exception.InvalidClientDataException;
import com.pasteleriaPri.Pasteleria.exception.InvalidOrderDataException;
import com.pasteleriaPri.Pasteleria.exception.NotFoundException;
import org.junit.jupiter.api.Test;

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
    void unknownExceptionMapsTo500() {
        assertEquals(500, ApiErrorMapper.map(new IllegalStateException("boom"), PATH).getStatus());
    }
}
