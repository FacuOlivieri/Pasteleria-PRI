package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.exception.InvalidClientDataException;
import com.pasteleriaPri.Pasteleria.helpers.Validator;
import com.pasteleriaPri.Pasteleria.service.IPasswordResetService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Recovering a forgotten password. */
@Controller
@RequestMapping("/pasteleria/password")
public class PasswordResetWebController {

    private static final String FORGOT_VIEW = "client/forgot-password";
    private static final String RESET_VIEW = "client/reset-password";

    @Autowired
    private IPasswordResetService passwordResetService;

    @GetMapping("/forgot")
    public String forgotForm() {
        return FORGOT_VIEW;
    }

    @PostMapping("/forgot")
    public String requestLink(@RequestParam(defaultValue = "") String emailDTO, Model model,
                              RedirectAttributes redirectAttributes) {
        if (!Validator.isValidEmail(emailDTO)) {
            model.addAttribute("emailDTO", emailDTO);
            model.addAttribute("emailError", "Ingresa un email válido.");
            return FORGOT_VIEW;
        }
        passwordResetService.requestReset(emailDTO);
        // Same answer whether the account exists or not.
        redirectAttributes.addFlashAttribute("resetNotice",
                "Si hay una cuenta con ese email, te enviamos un enlace para cambiar la contraseña.");
        return "redirect:/pasteleria/password/forgot";
    }

    @GetMapping("/reset")
    public String resetForm(@RequestParam(defaultValue = "") String token, Model model,
                            HttpServletResponse response) {
        hideReferrer(response);
        if (passwordResetService.isLinkValid(token)) {
            model.addAttribute("token", token);
        }
        return RESET_VIEW;
    }

    @PostMapping("/reset")
    public String choosePassword(@RequestParam(defaultValue = "") String token,
                                 @RequestParam(defaultValue = "") String passwordDTO,
                                 @RequestParam(defaultValue = "") String confirmPasswordDTO,
                                 Model model, HttpServletRequest request,
                                 HttpServletResponse response) throws ServletException {
        hideReferrer(response);
        try {
            if (!passwordResetService.resetPassword(token, passwordDTO, confirmPasswordDTO)) {
                return RESET_VIEW;
            }
        } catch (InvalidClientDataException e) {
            model.addAttribute("token", token);
            model.addAttribute("passwordError", e.getMessage());
            return RESET_VIEW;
        }
        // Only when signed in: logout ends the session, and a guest's cart lives there.
        if (request.getUserPrincipal() != null) {
            request.logout();
        }
        return "redirect:/pasteleria/login?passwordChanged";
    }

    // The link's secret is in the URL: the browser must not send it to other sites (fonts, social).
    private void hideReferrer(HttpServletResponse response) {
        response.setHeader("Referrer-Policy", "no-referrer");
    }
}
