package com.pasteleriaPri.Pasteleria.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

/**
 * Opens the H2 console in the dev profile only (RF-5). In any other profile this chain does
 * not exist and /h2-console falls into RouteAccess's "any other" rule (login required).
 * Runs before the main chain; it only matches /h2-console/**.
 */
@Configuration
@Profile("dev")
public class DevH2ConsoleSecurityConfig {

    @Bean
    @Order(1)
    SecurityFilterChain h2ConsoleSecurityFilterChain(HttpSecurity http) throws Exception {
        http.securityMatcher(PathPatternRequestMatcher.withDefaults().matcher("/h2-console/**"))
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                // The console's own forms carry no token; CSRF is off for this chain only.
                .csrf(csrf -> csrf.disable())
                // The console is built with iframes.
                .headers(h -> h.frameOptions(f -> f.sameOrigin()));
        return http.build();
    }
}
