package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.dto.CouponFormDTO;
import com.pasteleriaPri.Pasteleria.exception.InvalidCouponDataException;
import com.pasteleriaPri.Pasteleria.service.ICouponService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Coupons in the panel. No permission check here: RouteAccess covers /pasteleria/admin/**. */
@Controller
@RequestMapping("/pasteleria/admin/coupon")
public class AdminCouponWebController {

    @Autowired
    private ICouponService couponService;

    @GetMapping("/new")
    public String createForm(Model model) {
        model.addAttribute("couponForm", new CouponFormDTO());
        return "admin/coupon-form";
    }

    @PostMapping
    public String create(@ModelAttribute("couponForm") CouponFormDTO couponForm, Model model,
                         RedirectAttributes redirectAttributes) {
        try {
            couponService.create(couponForm);
        } catch (InvalidCouponDataException e) {
            model.addAttribute("couponErrors", e.getMessages());
            return "admin/coupon-form";
        }
        redirectAttributes.addFlashAttribute("adminMessage", "Cupón creado.");
        return "redirect:/pasteleria/admin/coupon";
    }
}
