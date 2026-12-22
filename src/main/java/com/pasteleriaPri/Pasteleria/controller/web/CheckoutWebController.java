package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.dto.CartDTO;
import com.pasteleriaPri.Pasteleria.dto.CheckoutFormDTO;
import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.dto.CouponPreviewDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderDTO;
import com.pasteleriaPri.Pasteleria.exception.CouponRejectedException;
import com.pasteleriaPri.Pasteleria.exception.InvalidOrderDataException;
import com.pasteleriaPri.Pasteleria.helpers.CouponRules;
import com.pasteleriaPri.Pasteleria.service.ICartService;
import com.pasteleriaPri.Pasteleria.service.ICheckoutService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.WebUtils;

@Controller
@RequestMapping("/pasteleria/checkout")
public class CheckoutWebController {

    private static final String LAST_ORDER = "lastOrder";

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

    @PostMapping("/coupon")
    public String applyCoupon(@ModelAttribute("checkoutForm") CheckoutFormDTO checkoutForm, Model model,
                              RedirectAttributes redirectAttributes,
                              @AuthenticationPrincipal ClientDTO client) {
        if (cartService.getItemCount() == 0) {
            return emptyCart(redirectAttributes);
        }
        return showWithTypedCoupon(checkoutForm, model, client);
    }

    @PostMapping("/coupon/remove")
    public String removeCoupon(@ModelAttribute("checkoutForm") CheckoutFormDTO checkoutForm, Model model,
                               RedirectAttributes redirectAttributes) {
        if (cartService.getItemCount() == 0) {
            return emptyCart(redirectAttributes);
        }
        checkoutForm.setCouponDTO(null);
        checkoutForm.setAppliedCouponDTO(null);
        return show(model);
    }

    @PostMapping
    public String place(@ModelAttribute("checkoutForm") CheckoutFormDTO checkoutForm, Model model,
                        RedirectAttributes redirectAttributes, HttpSession session,
                        @AuthenticationPrincipal ClientDTO client) {
        // One confirmation at a time per session: the second click of a double click waits
        // here and then finds the cart already emptied by the first.
        // shortcut: in-memory lock, needs a shared one if the app ever runs on several servers.
        synchronized (WebUtils.getSessionMutex(session)) {
            return placeOnce(checkoutForm, model, redirectAttributes, session, client);
        }
    }

    private String placeOnce(CheckoutFormDTO checkoutForm, Model model, RedirectAttributes redirectAttributes,
                             HttpSession session, ClientDTO client) {
        // Checked here and again in the service: this one is for the visitor who
        // left the tab open until the session expired, so they land back on the
        // cart instead of a stack trace.
        if (cartService.getItemCount() == 0) {
            // The browser shows the answer to the second click, so it must be the order, not an empty cart.
            OrderDTO lastOrder = (OrderDTO) session.getAttribute(LAST_ORDER);
            return lastOrder == null ? emptyCart(redirectAttributes) : confirmed(lastOrder, redirectAttributes);
        }

        // Never charge a discount the buyer has not seen, nor drop one without saying so.
        // Guests skip this: placeOrder rejects any code they send.
        if (client != null
                && !CouponRules.sameCode(checkoutForm.getCouponDTO(), checkoutForm.getAppliedCouponDTO())) {
            return showWithTypedCoupon(checkoutForm, model, client);
        }

        OrderDTO order;
        try {
            order = checkoutService.placeOrder(checkoutForm, client);
        } catch (CouponRejectedException e) {
            // Nothing was saved and the cart is intact: drop the coupon and keep what was typed.
            checkoutForm.setAppliedCouponDTO(null);
            model.addAttribute("couponError", e.getMessage());
            return show(model);
        } catch (InvalidOrderDataException e) {
            // Same as above, but the coupon stays: show it again with what was typed.
            model.addAttribute("orderError", e.getMessage());
            return showWithTypedCoupon(checkoutForm, model, client);
        }

        session.setAttribute(LAST_ORDER, order);
        return confirmed(order, redirectAttributes);
    }

    private String confirmed(OrderDTO order, RedirectAttributes redirectAttributes) {
        // Post/Redirect/Get: the confirmation must not be a refreshable POST, or
        // an F5 would place the same order twice.
        redirectAttributes.addFlashAttribute("order", order);
        return "redirect:/pasteleria/checkout/confirmation";
    }

    /** Applies what is in the coupon field; an empty field just leaves no coupon. */
    private String showWithTypedCoupon(CheckoutFormDTO form, Model model, ClientDTO client) {
        form.setAppliedCouponDTO(null);
        if (!CouponRules.normalizeCode(form.getCouponDTO()).isEmpty()) {
            try {
                CouponPreviewDTO preview = checkoutService.previewCoupon(form.getCouponDTO(), client);
                form.setCouponDTO(preview.getCodeDTO());
                form.setAppliedCouponDTO(preview.getCodeDTO());
                model.addAttribute("couponPreview", preview);
            } catch (CouponRejectedException e) {
                model.addAttribute("couponError", e.getMessage());
            }
        }
        return show(model);
    }

    private String show(Model model) {
        model.addAttribute("cart", cartService.getCart());
        return "checkout/form";
    }

    private String emptyCart(RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("cartMessage",
                "Tu carrito está vacío, no hay nada que confirmar.");
        return "redirect:/pasteleria/cart";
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
