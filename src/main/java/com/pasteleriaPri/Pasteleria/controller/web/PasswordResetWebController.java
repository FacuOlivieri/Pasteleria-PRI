package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.helpers.Validator;
import com.pasteleriaPri.Pasteleria.service.IPasswordResetService;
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
}
