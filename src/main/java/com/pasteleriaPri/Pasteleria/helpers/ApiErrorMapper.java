package com.pasteleriaPri.Pasteleria.helpers;

import com.pasteleriaPri.Pasteleria.dto.ApiErrorDTO;
import com.pasteleriaPri.Pasteleria.entity.OrderState;
import com.pasteleriaPri.Pasteleria.exception.DuplicateEmailException;
import com.pasteleriaPri.Pasteleria.exception.ForbiddenException;
import com.pasteleriaPri.Pasteleria.exception.HasDependenciesException;
import com.pasteleriaPri.Pasteleria.exception.ImageStorageException;
import com.pasteleriaPri.Pasteleria.exception.InvalidClientDataException;
import com.pasteleriaPri.Pasteleria.exception.InvalidImageTypeException;
import com.pasteleriaPri.Pasteleria.exception.InvalidOrderDataException;
import com.pasteleriaPri.Pasteleria.exception.InvalidPriceException;
import com.pasteleriaPri.Pasteleria.exception.InvalidProductDataException;
import org.springframework.validation.BindException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import com.pasteleriaPri.Pasteleria.exception.NotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Pure table "exception -> (status, Spanish message)" for the REST API (spec 004).
 * It does not log and never copies exception text it does not own into the body.
 */
public final class ApiErrorMapper {

    public static final String FORBIDDEN = "No tienes permiso para realizar esta acción.";
    public static final String UNAUTHENTICATED = "Inicia sesión para continuar.";
    public static final String CSRF_REJECTED = "Tu sesión venció o la petición ya no es válida. Vuelve a intentarlo.";
    public static final String NOT_FOUND = "No se encontró el recurso pedido.";
    public static final String METHOD_NOT_ALLOWED = "Método no permitido para esta ruta.";
    public static final String UNSUPPORTED_MEDIA_TYPE = "Tipo de contenido no soportado.";
    public static final String NOT_READABLE = "La petición no tiene un formato válido.";
    public static final String BAD_ID = "El identificador no es válido.";
    public static final String BAD_STATE = "El estado indicado no es válido.";
    public static final String BAD_DATA = "Algún dato de la petición no es válido.";
    public static final String HAS_DEPENDENCIES = "No se puede borrar porque tiene datos asociados.";
    public static final String BAD_IMAGE_TYPE = "La imagen debe ser JPG o PNG.";
    public static final String IMAGE_NOT_STORED = "No se pudo guardar la imagen.";
    public static final String BAD_PRODUCT = "Los datos del producto no son válidos.";
    public static final String BAD_CART = "La petición del carrito no es válida.";
    private static final String PRODUCT_PATH = "/api/pasteleria/admin/product";
    private static final String CART_PATH = "/api/pasteleria/cart/";
    public static final String UNEXPECTED ="Ocurrió un error inesperado. Inténtalo de nuevo más tarde.";

    private ApiErrorMapper() {
    }

    public static ApiErrorDTO map(Throwable e, String path) {
        // NotFoundException extends NullPointerException: it is matched by its own class only,
        // so a genuine NullPointerException falls through to the 500 below.
        if (e instanceof NotFoundException) {
            return build(HttpStatus.NOT_FOUND, NOT_FOUND, path);
        }
        if (e instanceof AuthenticationException) {
            return build(HttpStatus.UNAUTHORIZED, UNAUTHENTICATED, path);
        }
        // CsrfException extends AccessDeniedException: the more specific check goes first.
        if (e instanceof CsrfException) {
            return build(HttpStatus.FORBIDDEN, CSRF_REJECTED, path);
        }
        if (e instanceof ForbiddenException || e instanceof AccessDeniedException) {
            return build(HttpStatus.FORBIDDEN, FORBIDDEN, path);
        }
        // These messages are written in Spanish by the services themselves.
        if (e instanceof InvalidClientDataException || e instanceof InvalidOrderDataException) {
            return build(HttpStatus.BAD_REQUEST, e.getMessage(), path);
        }
        if (e instanceof DuplicateEmailException) {
            return build(HttpStatus.CONFLICT, e.getMessage(), path);
        }
        if (e instanceof HasDependenciesException) {
            return build(HttpStatus.CONFLICT, HAS_DEPENDENCIES, path);
        }
        // Subclasses first: the base InvalidProductDataException is the generic product error.
        if (e instanceof InvalidImageTypeException) {
            return build(HttpStatus.BAD_REQUEST, BAD_IMAGE_TYPE, path);
        }
        if (e instanceof ImageStorageException) {
            return build(HttpStatus.BAD_REQUEST, IMAGE_NOT_STORED, path);
        }
        if (e instanceof InvalidPriceException) {
            return build(HttpStatus.BAD_REQUEST, e.getMessage(), path);
        }
        if (e instanceof InvalidProductDataException) {
            return build(HttpStatus.BAD_REQUEST, BAD_PRODUCT, path);
        }
        if (isBindingFailure(e) && path != null) {
            if (path.startsWith(PRODUCT_PATH)) {
                return build(HttpStatus.BAD_REQUEST, BAD_PRODUCT, path);
            }
            if (path.startsWith(CART_PATH)) {
                return build(HttpStatus.BAD_REQUEST, BAD_CART, path);
            }
        }
        if (e instanceof HttpMessageNotReadableException) {
            return build(HttpStatus.BAD_REQUEST, NOT_READABLE, path);
        }
        if (e instanceof MethodArgumentTypeMismatchException mismatch) {
            return build(HttpStatus.BAD_REQUEST, typeMismatchMessage(mismatch), path);
        }
        if (e instanceof HttpRequestMethodNotSupportedException) {
            return build(HttpStatus.METHOD_NOT_ALLOWED, METHOD_NOT_ALLOWED, path);
        }
        if (e instanceof HttpMediaTypeNotSupportedException) {
            return build(HttpStatus.UNSUPPORTED_MEDIA_TYPE, UNSUPPORTED_MEDIA_TYPE, path);
        }
        if (e instanceof NoResourceFoundException || e instanceof NoHandlerFoundException) {
            return build(HttpStatus.NOT_FOUND, NOT_FOUND, path);
        }
        if (e instanceof ErrorResponse errorResponse) {
            return build(HttpStatus.valueOf(errorResponse.getStatusCode().value()), BAD_DATA, path);
        }
        return build(HttpStatus.INTERNAL_SERVER_ERROR, UNEXPECTED, path);
    }

    // Form binding (also a bound-but-invalid @ModelAttribute) and path/param type mismatches.
    private static boolean isBindingFailure(Throwable e) {
        return e instanceof MethodArgumentTypeMismatchException
                || e instanceof BindException
                || e instanceof HandlerMethodValidationException;
    }

    private static String typeMismatchMessage(MethodArgumentTypeMismatchException e) {
        if (Long.class.equals(e.getRequiredType())) {
            return BAD_ID;
        }
        if (OrderState.class.equals(e.getRequiredType())) {
            return BAD_STATE;
        }
        return BAD_DATA;
    }

    private static ApiErrorDTO build(HttpStatus status, String message, String path) {
        return ApiErrorDTO.builder()
                .status(status.value())
                .error(status.getReasonPhrase())
                .message(message)
                .path(path)
                .build();
    }
}
