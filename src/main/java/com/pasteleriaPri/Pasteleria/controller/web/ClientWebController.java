package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.exception.DuplicateEmailException;
import com.pasteleriaPri.Pasteleria.exception.InvalidClientDataException;
import com.pasteleriaPri.Pasteleria.service.IClientService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/pasteleria/client")
public class ClientWebController {

    @Autowired
    private IClientService clientService;

    @GetMapping("/new")
    public String createForm(Model model) {
        if (!model.containsAttribute("clientDTO")) {
            model.addAttribute("clientDTO", new ClientDTO());
        }
        return "client/form";
    }

    @PostMapping
    public String create(@ModelAttribute ClientDTO clientDTO, RedirectAttributes redirectAttributes) {
        try {
            clientService.save(clientDTO);
        } catch (DuplicateEmailException | InvalidClientDataException e) {
            // Never echo the password back into the re-rendered form (RF-5).
            clientDTO.setPasswordDTO(null);
            redirectAttributes.addFlashAttribute("registerError", e.getMessage());
            redirectAttributes.addFlashAttribute("clientDTO", clientDTO);
            return "redirect:/pasteleria/client/new";
        }

        // Straight to the sign-in page rather than home: the account exists but the
        // visitor is not signed in yet, and this puts them where they can act on it.
        redirectAttributes.addFlashAttribute("loginNotice",
                "Tu cuenta fue creada. Inicia sesión para continuar.");
        return "redirect:/pasteleria/login";
    }
}