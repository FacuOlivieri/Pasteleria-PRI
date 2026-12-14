package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.dto.CartDTO;
import com.pasteleriaPri.Pasteleria.dto.CheckoutFormDTO;
import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderDTO;
import com.pasteleriaPri.Pasteleria.service.ICartService;
import com.pasteleriaPri.Pasteleria.service.ICheckoutService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/pasteleria/checkout")
public class CheckoutWebController {

    @Autowired
    private ICheckoutService checkoutService;

    @Autowired
    private ICartService cartService;

    @GetMapping
    public String form(Model model, @AuthenticationPrincipal ClientDTO client) {
        CartDTO cart = cartService.getCart();

        if (cart.getItemsDTO().isEmpty()) {
            return "redirect:/pasteleria/cart";
        }

        model.addAttribute("cart", cart);
        model.addAttribute("checkoutForm", checkoutService.prefillForm(client));
        return "checkout/form";
    }

    @PostMapping
    public String place(@ModelAttribute("checkoutForm") CheckoutFormDTO checkoutForm,
                        RedirectAttributes redirectAttributes,
                        @AuthenticationPrincipal ClientDTO client) {
        // Checked here and again in the service: this one is for the visitor who
        // left the tab open until the session expired, so they land back on the
        // cart instead of a stack trace.
        if (cartService.getItemCount() == 0) {
            redirectAttributes.addFlashAttribute("cartMessage",
                    "Tu carrito está vacío, no hay nada que confirmar.");
            return "redirect:/pasteleria/cart";
        }

        OrderDTO order = checkoutService.placeOrder(checkoutForm, client);

        // Post/Redirect/Get: the confirmation must not be a refreshable POST, or
        // an F5 would place the same order twice.
        redirectAttributes.addFlashAttribute("order", order);
        return "redirect:/pasteleria/checkout/confirmation";
    }

    @GetMapping("/confirmation")
    public String confirmation(Model model) {
        // A flash attribute lives exactly one redirect. Reaching this URL any
        // other way - a refresh, a bookmark - has no order to show.
        if (!model.containsAttribute("order")) {
            return "redirect:/pasteleria/product";
        }
        return "checkout/confirmation";
    }
}
