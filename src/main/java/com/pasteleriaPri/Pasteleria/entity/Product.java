package com.pasteleriaPri.Pasteleria.entity;

import java.math.BigDecimal;
import jakarta.persistence.*;
import lombok.*;

import java.util.List;

@Entity
@Table(name = "products")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idProduct;

    private String prodName;
    @Column(precision = 10, scale = 2)
    private BigDecimal prodPrice;
    private String prodDescription;

    // EAGER because Mapper.toProductDTO() is reached from callers with no
    // transaction of their own (ProductBoxService, ProductService.update),
    // where a lazy collection would only survive on open-in-view.
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "product_images", joinColumns = @JoinColumn(name = "product_id"))
    @OrderColumn(name = "image_order")
    @Column(name = "image_path")
    private List<String> images;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_type_id")
    private ProductType productType;

    @ManyToMany(mappedBy = "products")
    private List<ProductBox> productBoxes;
}
