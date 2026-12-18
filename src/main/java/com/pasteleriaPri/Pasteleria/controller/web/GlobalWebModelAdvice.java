package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.service.ICartService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Model attributes every web page needs, so no individual controller has to
 * remember them: the navbar cart badge and who is signed in.
 *
 * Scoped with assignableTypes rather than left global. Living in controller.web
 * is NOT what limits this advice - a @ControllerAdvice applies application-wide
 * regardless of its package, so without this list it would also fire for the
 * @RestControllers in controller.rest and pour view state into JSON responses.
 * New web controllers have to be added to this list.
 */
@ControllerAdvice(assignableTypes = {
        AdminWebController.class,
        AdminCouponWebController.class,
        HomeWebController.class,
        ProductWebController.class,
        CartWebController.class,
        CheckoutWebController.class,
        ClientWebController.class,
        LoginWebController.class,
        PasswordResetWebController.class,
        ErrorWebController.class
})
public class GlobalWebModelAdvice {

    @Autowired
    private ICartService cartService;

    @ModelAttribute("cartItemCount")
    public int cartItemCount() {
        return cartService.getItemCount();
    }

    /**
     * Null when nobody is signed in - the header fragment keys its whole
     * signed-in/signed-out state off that. The principal is built without a
     * password (see ClientAuthenticationProvider), so it is safe to hand to a
     * template.
     */
    @ModelAttribute("loggedClient")
    public ClientDTO loggedClient(@AuthenticationPrincipal ClientDTO client) {
        return client;
    }

    /**
     * Whether the pastry shop itself is signed in. The header keys its whole
     * shape off this, so it lives here instead of being spelled out as
     * {@code loggedClient.roleDTO.name() == 'ADMIN'} in three places in the
     * template - three places is three chances to write it differently.
     *
     * This decides what a page SHOWS, never what it ALLOWS: RouteAccess
     * (Spring Security) is what actually guards the admin routes.
     */
    @ModelAttribute("isAdmin")
    public boolean isAdmin(@AuthenticationPrincipal ClientDTO client) {
        return client != null && client.getRoleDTO() == ClientRole.ADMIN;
    }
}