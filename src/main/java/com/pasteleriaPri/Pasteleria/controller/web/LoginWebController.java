package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.dto.LoginFormDTO;
import com.pasteleriaPri.Pasteleria.service.IClientService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Sign in and sign out.
 *
 * Deviation from THYMELEAF-CONVENTIONS.md, on purpose and for the same reason
 * HomeWebController takes it: there is no class-level
 * {@code @RequestMapping("/pasteleria/<resource>")} here, because signing in is
 * an action, not a resource. Routes are declared per method instead.
 */
@Controller
public class LoginWebController {

    @Autowired
    private IClientService clientService;

    @GetMapping("/pasteleria/login")
    public String loginForm(Model model) {
        if (!model.containsAttribute("loginFormDTO")) {
            model.addAttribute("loginFormDTO", new LoginFormDTO());
        }
        return "client/login";
    }

    /**
     * POST, not GET, on purpose: a GET logout can be fired by any {@code <img>} tag
     * on any page, and browsers happily prefetch links. Signing someone out is a
     * state change, so it takes a form submit.
     */
    @PostMapping("/pasteleria/logout")
    public String logout(RedirectAttributes redirectAttributes) {
        clientService.logout();
        redirectAttributes.addFlashAttribute("pageMessage", "Cerraste sesión.");
        return "redirect:/pasteleria";
    }
}
