package com.pasteleriaPri.Pasteleria.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;

/**
 * Serves the external uploads folder that FileStorageService writes to.
 *
 * Separate from static/ on purpose: static/ is packaged inside the JAR and is
 * read-only at runtime, which is exactly what an uploaded file cannot be.
 */
@Configuration
public class UploadWebConfig implements WebMvcConfigurer {

    // Same property FileStorageService reads, so both always agree on the folder.
    @Value("${app.uploads.dir:./uploads}")
    private String uploadsDir;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = Path.of(uploadsDir).toAbsolutePath().normalize().toUri().toString();

        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(location);
    }
}
