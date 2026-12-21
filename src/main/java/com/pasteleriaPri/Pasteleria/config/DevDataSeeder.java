package com.pasteleriaPri.Pasteleria.config;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.entity.ProductType;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductTypeRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.ArrayList;
import java.util.List;

/**
 * Fills the database with demo catalog data so the web pages have something to
 * render. Active under the "dev" (H2, in memory) and "local" (MariaDB via XAMPP)
 * profiles: {@code ./mvnw spring-boot:run -Dspring-boot.run.profiles=local}
 *
 * Safe against the persistent "local" database: the {@code count() > 0} guard
 * below means it seeds once, on an empty catalog, and never again. It is not
 * active under "test", which builds its own fixtures.
 *
 * This writes through the repositories rather than the services on purpose: the
 * admin account below needs a role that ClientService.save() refuses to accept
 * from a DTO, by design. A seeder is infrastructure, not a web controller, so
 * the "call the service layer only" rule of THYMELEAF-CONVENTIONS.md does not
 * apply to it.
 */
@Configuration
@Profile({"dev", "local"})
public class DevDataSeeder {

    /**
     * The pastry shop's own account, so the admin panel is reachable in dev.
     *
     * It exists here and not in the registration flow because ClientService.save()
     * always writes CLIENT: an ADMIN is made deliberately. On a real database this
     * is the same job, done once, with an UPDATE by hand.
     */
    @Bean
    public CommandLineRunner seedAdmin(ClientRepository clientRepository, PasswordEncoder passwordEncoder) {
        return args -> {
            String adminEmail = "pastelera@pasteleriapri.com";

            if (clientRepository.findByEmail(adminEmail).isPresent()) {
                return;
            }

            clientRepository.save(Client.builder()
                    .username("Pri")
                    .surname("Pastelera")
                    .email(adminEmail)
                    // Stored hashed, like every client password. The known dev password
                    // still means this account must never reach production as-is.
                    .password(passwordEncoder.encode("Pasteleria1!"))
                    .phone("1100000000")
                    .address("Av. Corrientes 1234")
                    .city("Buenos Aires")
                    .role(ClientRole.ADMIN)
                    .build());
        };
    }

    @Bean
    public CommandLineRunner seedCatalog(ProductTypeRepository productTypeRepository,
                                         ProductRepository productRepository) {
        return args -> {
            if (productRepository.count() > 0) {
                return;
            }

            ProductType cakes = saveType(productTypeRepository, "Tortas");
            ProductType cupcakes = saveType(productTypeRepository, "Cupcakes");
            ProductType macarons = saveType(productTypeRepository, "Macarons");
            ProductType chocolates = saveType(productTypeRepository, "Bombones");

            productRepository.saveAll(List.of(
                    product("Torta Violeta", new BigDecimal("18500.00"), cakes,
                            "Three layers of vanilla sponge, wild berry cream and a violet glaze mirror finish.",
                            "/images/red-velvet-cake.svg", "/images/strawberry-tart.svg"),
                    product("Torta Selva Negra", new BigDecimal("21000.00"), cakes,
                            "Dark chocolate sponge soaked in cherry syrup, chantilly cream and shaved chocolate.",
                            "/images/chocolate-lava-cake.svg", "/images/chocotorta.webp", "/images/Tiramisu.webp"),
                    product("Torta Red Velvet", new BigDecimal("22500.00"), cakes,
                            "The classic red velvet with a cream cheese frosting we whip fresh every morning.",
                            "/images/red-velvet-cake.svg", "/images/red-velvet-cupcake.svg"),
                    product("Cheesecake de Frutos Rojos", new BigDecimal("19800.00"), cakes,
                            "Baked cheesecake on a butter biscuit base, crowned with a warm red fruit compote.",
                            "/images/strawberry-tart.svg"),

                    product("Cupcake de Vainilla", new BigDecimal("2400.00"), cupcakes,
                            "Madagascar vanilla sponge with a swirl of Italian meringue buttercream.",
                            "/images/lemon-cupcake.svg"),
                    product("Cupcake de Chocolate", new BigDecimal("2600.00"), cupcakes,
                            "Intense cocoa sponge with a molten dulce de leche heart.",
                            "/images/red-velvet-cupcake.svg", "/images/chocolate-lava-cake.svg"),
                    product("Cupcake de Limon", new BigDecimal("2500.00"), cupcakes,
                            "Lemon zest sponge, lemon curd centre and a torched meringue crown.",
                            "/images/lemon-cupcake.svg"),

                    product("Macaron de Pistacho", new BigDecimal("1200.00"), macarons,
                            "Crisp shell, tender centre, Sicilian pistachio ganache.",
                            "/images/croissant.svg"),
                    product("Macaron de Frambuesa", new BigDecimal("1200.00"), macarons,
                            "Raspberry ganache with a touch of rose water.",
                            "/images/croissant.svg"),
                    // Left without images on purpose: it is the only card that
                    // exercises the initial-letter placeholder.
                    product("Macaron de Chocolate Blanco", new BigDecimal("1250.00"), macarons,
                            "White chocolate and Tahitian vanilla, finished with edible gold dust."),

                    product("Bombon de Dulce de Leche", new BigDecimal("950.00"), chocolates,
                            "Dark chocolate shell filled with slow-cooked dulce de leche.",
                            "/images/chocotorta.webp"),
                    product("Bombon de Maracuya", new BigDecimal("1050.00"), chocolates,
                            "Passion fruit ganache balanced by a 70% cocoa shell.",
                            "/images/Tiramisu.webp")
            ));
        };
    }

    private ProductType saveType(ProductTypeRepository repository, String name) {
        ProductType productType = new ProductType();
        productType.setProductTypeName(name);
        return repository.save(productType);
    }

    private Product product(String name, BigDecimal price, ProductType type, String description, String... images) {
        return Product.builder()
                .prodName(name)
                .prodPrice(price)
                .prodDescription(description)
                .productType(type)
                .images(new ArrayList<>(List.of(images)))
                .build();
    }
}