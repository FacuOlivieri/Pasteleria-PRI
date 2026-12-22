package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.dto.ContactFormDTO;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.helpers.HourlyCap;
import com.pasteleriaPri.Pasteleria.service.IEmailService;
import jakarta.mail.MessagingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Instant;

/**
 * Landing page and its contact form.
 *
 * Deviation from THYMELEAF-CONVENTIONS.md, on purpose: there is no class-level
 * {@code @RequestMapping("/pasteleria/<resource>")} here, because the home page
 * is not a resource. Routes are declared per method instead.
 */
@Controller
public class HomeWebController {

    private static final Logger log = LoggerFactory.getLogger(HomeWebController.class);

    @Autowired
    private IEmailService emailService;

    private HourlyCap contactCap;

    @Value("${app.contact.max-emails-per-hour}")
    void setMaxContactEmailsPerHour(int maxEmailsPerHour) {
        contactCap = new HourlyCap(maxEmailsPerHour);
    }

    @GetMapping({"/", "/pasteleria"})
    public String home(Model model, @AuthenticationPrincipal ClientDTO client) {
        // The pastry shop's front door is her panel, not the shop window. The
        // landing page sells cakes to visitors; she is the one baking them.
        // Side effect worth knowing: while signed in as ADMIN there is no way to
        // see the public landing page - signing out is the way back to it.
        if (client != null && client.getRoleDTO() == ClientRole.ADMIN) {
            return "redirect:/pasteleria/admin";
        }

        // A failed submit redirects back with the filled DTO as a flash attribute,
        // so only seed an empty one when there is nothing to restore.
        if (!model.containsAttribute("contactFormDTO")) {
            model.addAttribute("contactFormDTO", new ContactFormDTO());
        }
        return "index";
    }

    @PostMapping("/pasteleria/contact")
    public String contact(@ModelAttribute ContactFormDTO contactFormDTO,
                          RedirectAttributes redirectAttributes) {
        if (contactCap.tryAcquire(Instant.now())) {
            try {
                emailService.sendContactMessage(contactFormDTO);
                redirectAttributes.addFlashAttribute("contactSuccess",
                        "Gracias por escribirnos. Te responderemos pronto.");
                return "redirect:/pasteleria#contacto";
            } catch (MessagingException | RuntimeException e) {
                // MessagingException is checked; the mail server can also fail with an
                // unchecked MailException. Neither should reach the whitelabel error
                // page, so both fall through to the message on the form.
                log.error("Failed to send contact message", e);
            }
        } else {
            log.warn("Hourly contact email limit reached: message not sent");
        }
        redirectAttributes.addFlashAttribute("contactError",
                "No pudimos enviar tu mensaje en este momento. Inténtalo de nuevo más tarde.");
        redirectAttributes.addFlashAttribute("contactFormDTO", contactFormDTO);
        return "redirect:/pasteleria#contacto";
    }
}