package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.dto.LoginFormDTO;
import com.pasteleriaPri.Pasteleria.helpers.LoginOrigin;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;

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

    @GetMapping("/pasteleria/login")
    public String loginForm(@RequestParam(required = false) String origin,
                            HttpServletRequest request, Model model) {
        LoginOrigin.sanitize(origin).ifPresent(valid -> model.addAttribute("origin", valid));
        // The flag has no value, and not every servlet implementation reads that as "": check presence.
        if (request.getParameterMap().containsKey("passwordChanged")) {
            model.addAttribute("loginNotice", "Tu contraseña se cambió. Inicia sesión con la nueva.");
        }
        if (!model.containsAttribute("loginFormDTO")) {
            model.addAttribute("loginFormDTO", new LoginFormDTO());
        }
        return "client/login";
    }

    /**
     * Route declaration only: Spring Security's LogoutFilter intercepts this POST first
     * (invalidates the session, then redirects home). Declared so a GET answers 405
     * instead of 404. POST, not GET, on purpose: a GET logout can be fired by any
     * {@code <img>} tag, and browsers prefetch links.
     */
    @PostMapping("/pasteleria/logout")
    public void logout() {
        // Intentionally empty, see above.
    }
}
