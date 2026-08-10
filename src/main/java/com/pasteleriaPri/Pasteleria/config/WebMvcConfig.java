package com.pasteleriaPri.Pasteleria.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Where the admin guard is wired to URLs. Both patterns matter: the panel and the
 * JSON endpoints behind it are two doors into the same room, and a guard on only
 * one of them is decoration.
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Autowired
    private AdminInterceptor adminInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(adminInterceptor)
                .addPathPatterns("/pasteleria/admin/**", "/api/pasteleria/admin/**");
    }
}
