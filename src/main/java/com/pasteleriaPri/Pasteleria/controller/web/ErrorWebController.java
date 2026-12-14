package com.pasteleriaPri.Pasteleria.controller.web;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.WebAttributes;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * The 403 page. Spring Security forwards here when access is denied; the exception it
 * stored on the request tells a missing role apart from a failed CSRF check.
 *
 * Deviation from THYMELEAF-CONVENTIONS.md: no class-level resource mapping, this is an
 * error page, not a resource. No HTTP method is fixed on purpose: a forward keeps the
 * original method, so a denied POST arrives here as a POST.
 */
@Controller
public class ErrorWebController {

    static final String PERMISSION_MESSAGE = "No tienes permiso para acceder a esta página.";
    static final String CSRF_MESSAGE = "Tu sesión venció o el formulario ya no es válido. Vuelve a intentarlo.";

    @RequestMapping("/pasteleria/error/forbidden")
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public String forbidden(
            @RequestAttribute(name = WebAttributes.ACCESS_DENIED_403, required = false) AccessDeniedException cause,
            Model model) {
        model.addAttribute("errorMessage", cause instanceof CsrfException ? CSRF_MESSAGE : PERMISSION_MESSAGE);
        return "error/forbidden";
    }
}
