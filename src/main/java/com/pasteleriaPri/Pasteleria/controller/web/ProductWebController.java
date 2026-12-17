package com.pasteleriaPri.Pasteleria.controller.web;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.dto.CartItemDTO;
import com.pasteleriaPri.Pasteleria.dto.ProductDTO;
import com.pasteleriaPri.Pasteleria.helpers.Money;
import com.pasteleriaPri.Pasteleria.service.ICartService;
import com.pasteleriaPri.Pasteleria.service.IProductService;
import com.pasteleriaPri.Pasteleria.service.IProductTypeService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.HashMap;
import java.util.Map;

@Controller
@RequestMapping("/pasteleria/product")
public class ProductWebController {

    @Autowired
    private IProductService productService;

    @Autowired
    private IProductTypeService productTypeService;

    @Autowired
    private ICartService cartService;

    /**
     * Catalog. Every filter is optional and they combine, which is why this goes
     * through findAllByFilters instead of chaining the older single-criterion
     * methods. The submitted values are echoed back into the model so the filter
     * bar stays filled in after the page reloads.
     */
    @GetMapping
    public String list(@RequestParam(required = false) Long typeId,
                       @RequestParam(required = false) BigDecimal minPrice,
                       @RequestParam(required = false) BigDecimal maxPrice,
                       Model model) {
        minPrice = Money.boundLimit(minPrice);
        maxPrice = Money.boundLimit(maxPrice);
        model.addAttribute("products", productService.findAllByFilters(typeId, minPrice, maxPrice));
        model.addAttribute("productTypes", productTypeService.findAll());
        model.addAttribute("selectedTypeId", typeId);
        model.addAttribute("selectedMinPrice", minPrice);
        model.addAttribute("selectedMaxPrice", maxPrice);
        model.addAttribute("returnUrl", buildReturnUrl(typeId, minPrice, maxPrice));
        model.addAttribute("cartQuantities", cartQuantitiesByProductId());
        return "product/list";
    }

    /** Prefills each card's stepper with what is already in the visitor's cart. */
    private Map<Long, Integer> cartQuantitiesByProductId() {
        Map<Long, Integer> quantities = new HashMap<>();
        for (CartItemDTO item : cartService.getCart().getItemsDTO()) {
            quantities.put(item.getProductDTO().getIdProductDTO(), item.getQuantityDTO());
        }
        return quantities;
    }

    /**
     String builder, de esta manera unimos la URL cada variable que aplicamos al filtro
     */
    private String buildReturnUrl(Long typeId, BigDecimal minPrice, BigDecimal maxPrice) {
        StringBuilder url = new StringBuilder("/pasteleria/product");
        String separator = "?";

        if (typeId != null) {
            url.append(separator).append("typeId=").append(typeId);
            separator = "&";
        }
        if (minPrice != null) {
            url.append(separator).append("minPrice=").append(minPrice.toPlainString());
            separator = "&";
        }
        if (maxPrice != null) {
            url.append(separator).append("maxPrice=").append(maxPrice.toPlainString());
        }
        return url.toString();
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        // NotFoundException is left to propagate on purpose. It extends
        // NullPointerException, and THYMELEAF-CONVENTIONS.md is explicit that this
        // gap deserves one shared @ControllerAdvice, not an ad-hoc catch per
        // controller. Flagged, not improvised.
        ProductDTO product = productService.findById(id).orElseThrow();
        model.addAttribute("product", product);
        return "product/detail";
    }
}