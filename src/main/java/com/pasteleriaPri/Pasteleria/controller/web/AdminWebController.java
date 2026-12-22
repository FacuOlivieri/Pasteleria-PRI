package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.dto.AdminProductFormDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderPageDTO;
import com.pasteleriaPri.Pasteleria.entity.OrderState;
import com.pasteleriaPri.Pasteleria.exception.InvalidProductDataException;
import com.pasteleriaPri.Pasteleria.helpers.OrderStateFilter;
import com.pasteleriaPri.Pasteleria.service.IAdminProductService;
import com.pasteleriaPri.Pasteleria.service.IEmailService;
import com.pasteleriaPri.Pasteleria.service.IOrderService;
import com.pasteleriaPri.Pasteleria.service.IProductTypeService;
import jakarta.mail.MessagingException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * The pastry shop's panel.
 *
 * There is no permission check in this class on purpose: RouteAccess (Spring Security) covers
 * every /pasteleria/admin/** route. Adding a second check here
 * would suggest the central rule is optional, and the next controller would then
 * be written without one.
 */
@Controller
@RequestMapping("/pasteleria/admin")
public class AdminWebController {

    @Autowired
    private IAdminProductService adminProductService;

    @Autowired
    private IProductTypeService productTypeService;

    @Autowired
    private IOrderService orderService;

    @Autowired
    private IEmailService emailService;

    @GetMapping
    public String dashboard(Model model) {
        model.addAttribute("productCount", adminProductService.findAll().size());
        model.addAttribute("orderCount", orderService.count());
        return "admin/dashboard";
    }

    @GetMapping("/product")
    public String list(Model model) {
        model.addAttribute("products", adminProductService.findAll());
        return "admin/product-list";
    }

    @GetMapping("/product/new")
    public String createForm(Model model) {
        model.addAttribute("productForm", adminProductService.newForm());
        model.addAttribute("productTypes", productTypeService.findAll());
        return "admin/product-form";
    }

    @GetMapping("/product/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        model.addAttribute("productForm", adminProductService.editForm(id));
        model.addAttribute("productTypes", productTypeService.findAll());
        return "admin/product-form";
    }

    /**
     * One route for create and edit: the form carries the id when it is an edit,
     * and AdminProductService picks save or update from that.
     */
    /**
     * Re-renders the same form (no redirect) on an invalid image, rather than
     * flashing the form back across a redirect: a MultipartFile is backed by a
     * temp file that is gone by the time a redirected request would read it back
     * out of the flash/session, and browsers never prefill file inputs anyway.
     */
    @PostMapping("/product")
    public String save(@ModelAttribute("productForm") AdminProductFormDTO productForm,
                       Model model,
                       RedirectAttributes redirectAttributes) {
        boolean isNew = productForm.getIdDTO() == null;

        try {
            adminProductService.save(productForm);
        } catch (InvalidProductDataException e) {
            model.addAttribute("productTypes", productTypeService.findAll());
            model.addAttribute("adminError", e.getMessage());
            return "admin/product-form";
        }

        redirectAttributes.addFlashAttribute("adminMessage",
                isNew ? "Producto creado." : "Producto actualizado.");
        return "redirect:/pasteleria/admin/product";
    }

    @PostMapping("/product/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        adminProductService.delete(id);
        redirectAttributes.addFlashAttribute("adminMessage", "Producto eliminado.");
        return "redirect:/pasteleria/admin/product";
    }

    @GetMapping("/order")
    public String orderList(@RequestParam(required = false) String state,
                            @RequestParam(defaultValue = "1") int page, Model model) {
        OrderState activeState = OrderStateFilter.parse(state).orElse(null);
        OrderPageDTO orderPage = orderService.findNewestFirst(activeState, Math.max(page, 1));
        // Past the end (old link, or orders deleted meanwhile): show the last page instead of an empty one.
        if (orderPage.getOrders().isEmpty() && orderPage.getTotalPages() > 0) {
            orderPage = orderService.findNewestFirst(activeState, orderPage.getTotalPages());
        }
        model.addAttribute("orders", orderPage.getOrders());
        model.addAttribute("page", orderPage.getPage());
        model.addAttribute("totalPages", orderPage.getTotalPages());
        model.addAttribute("invalidState", OrderStateFilter.isInvalid(state));
        // count() only runs when a filter came back empty: it tells "no orders at all" from "none in this state".
        model.addAttribute("noOrdersAtAll", orderPage.getOrders().isEmpty()
                && (activeState == null || orderService.count() == 0));
        model.addAttribute("orderStates", OrderState.values());
        model.addAttribute("activeState", activeState);
        return "admin/order-list";
    }

    @GetMapping("/order/{id}")
    public String orderDetail(@PathVariable Long id, @RequestParam(required = false) String state, Model model) {
        // An invalid filter is ignored silently here; only the list warns about it.
        model.addAttribute("activeState", OrderStateFilter.parse(state).orElse(null));
        model.addAttribute("order", orderService.findById(id).orElseThrow());
        model.addAttribute("orderStates", OrderState.values());
        return "admin/order-detail";
    }

    @PostMapping("/order/{id}/state")
    public String changeOrderState(@PathVariable Long id, @RequestParam OrderState orderState,
                                    @RequestParam(required = false) String state,
                                    RedirectAttributes redirectAttributes) {
        orderService.updateOrderState(id, orderState);
        redirectAttributes.addFlashAttribute("adminMessage", "Estado actualizado.");
        return redirectToDetail(id, OrderStateFilter.parse(state).orElse(null), redirectAttributes);
    }

    /**
     * Its own button, separate from changing the state: an admin fixing a
     * mis-click should not have to spam the customer, and re-sending a
     * notification should not require touching the state again.
     */
    @PostMapping("/order/{id}/notify")
    public String notifyCustomer(@PathVariable Long id, @RequestParam(required = false) String state,
                                 RedirectAttributes redirectAttributes) {
        try {
            emailService.sendOrderStatusUpdate(orderService.findById(id).orElseThrow());
            redirectAttributes.addFlashAttribute("adminMessage", "Cliente notificado.");
        } catch (MessagingException | RuntimeException e) {
            redirectAttributes.addFlashAttribute("adminError", "No se pudo enviar el mail.");
        }
        return redirectToDetail(id, OrderStateFilter.parse(state).orElse(null), redirectAttributes);
    }

    /** The filter travelling back comes from the enum name, never from the received text. */
    private String redirectToDetail(Long id, OrderState activeState, RedirectAttributes redirectAttributes) {
        if (activeState != null) {
            redirectAttributes.addAttribute("state", activeState.name());
        }
        return "redirect:/pasteleria/admin/order/" + id;
    }
}
