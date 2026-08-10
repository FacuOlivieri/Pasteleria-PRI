package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.dto.AdminProductFormDTO;
import com.pasteleriaPri.Pasteleria.service.IAdminProductService;
import com.pasteleriaPri.Pasteleria.service.IProductTypeService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * The pastry shop's panel.
 *
 * There is no permission check in this class on purpose: AdminInterceptor covers
 * every /pasteleria/admin/** route from WebMvcConfig. Adding a second check here
 * would suggest the interceptor is optional, and the next controller would then
 * be written without one.
 */
@Controller
@RequestMapping("/pasteleria/admin")
public class AdminWebController {

    @Autowired
    private IAdminProductService adminProductService;

    @Autowired
    private IProductTypeService productTypeService;

    @GetMapping
    public String dashboard(Model model) {
        model.addAttribute("productCount", adminProductService.findAll().size());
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
    @PostMapping("/product")
    public String save(@ModelAttribute("productForm") AdminProductFormDTO productForm,
                       RedirectAttributes redirectAttributes) {
        boolean isNew = productForm.getIdDTO() == null;
        adminProductService.save(productForm);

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
}
