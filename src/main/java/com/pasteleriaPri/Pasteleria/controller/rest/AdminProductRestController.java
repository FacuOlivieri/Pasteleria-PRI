package com.pasteleriaPri.Pasteleria.controller.rest;

import com.pasteleriaPri.Pasteleria.dto.AdminProductFormDTO;
import com.pasteleriaPri.Pasteleria.dto.ProductDTO;
import com.pasteleriaPri.Pasteleria.service.IAdminProductService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

/**
 * JSON side of the admin panel.
 *
 * It sits under /api/pasteleria/admin rather than beside the public product API,
 * because that prefix is what AdminInterceptor guards. A management endpoint left
 * under the public prefix would be reachable by anyone.
 */
@RestController
@RequestMapping("/api/pasteleria/admin/product")
public class AdminProductRestController {

    @Autowired
    private IAdminProductService adminProductService;

    @GetMapping
    public ResponseEntity<List<ProductDTO>> findAll() {
        return ResponseEntity.ok(adminProductService.findAll());
    }

    @PostMapping
    public ResponseEntity<ProductDTO> create(@RequestBody AdminProductFormDTO form) {
        form.setIdDTO(null);
        ProductDTO created = adminProductService.save(form);
        return ResponseEntity.created(URI.create("/api/pasteleria/admin/product")).body(created);
    }

    @PutMapping("/{id}")
    public ResponseEntity<ProductDTO> update(@PathVariable Long id, @RequestBody AdminProductFormDTO form) {
        form.setIdDTO(id);
        return ResponseEntity.ok(adminProductService.save(form));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        adminProductService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
