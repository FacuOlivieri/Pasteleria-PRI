package com.pasteleriaPri.Pasteleria.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.savedrequest.NullRequestCache;

/**
 * Transitional security setup: the chain lets every request through so the app
 * behaves as before and AdminInterceptor stays the only access control.
 * Later tasks of spec 002 tighten it.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final String LOGIN_URL = "/pasteleria/login";
    private static final String LOGOUT_URL = "/pasteleria/logout";

    @Autowired
    private LoginSuccessHandler loginSuccessHandler;

    @Autowired
    private LoginFailureHandler loginFailureHandler;

    @Autowired
    private AppLogoutSuccessHandler logoutSuccessHandler;

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .csrf(csrf -> csrf.disable())
                .requestCache(cache -> cache.requestCache(new NullRequestCache()))
                // Same session, new id: keeps attributes (the session-scoped cart) and stops fixation.
                .sessionManagement(session -> session.sessionFixation(fixation -> fixation.changeSessionId()))
                .formLogin(form -> form
                        .loginPage(LOGIN_URL)
                        .loginProcessingUrl(LOGIN_URL)
                        .usernameParameter("emailDTO")
                        .passwordParameter("passwordDTO")
                        .successHandler(loginSuccessHandler)
                        .failureHandler(loginFailureHandler))
                // Not logoutUrl(): with CSRF off it matches every HTTP method, even GET.
                .logout(logout -> logout
                        .logoutRequestMatcher(PathPatternRequestMatcher.withDefaults()
                                .matcher(HttpMethod.POST, LOGOUT_URL))
                        .invalidateHttpSession(true)
                        .logoutSuccessHandler(logoutSuccessHandler));
        return http.build();
    }
}
