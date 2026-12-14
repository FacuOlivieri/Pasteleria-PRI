package com.pasteleriaPri.Pasteleria.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.authentication.Http403ForbiddenEntryPoint;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.savedrequest.NullRequestCache;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;

/**
 * Wires the security chain. Who may open what is decided only in RouteAccess.
 * CSRF is still off here (a later task of spec 002 turns it on).
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final String LOGIN_URL = "/pasteleria/login";
    private static final String LOGOUT_URL = "/pasteleria/logout";

    @Autowired
    private RouteAccess routeAccess;

    @Autowired
    private LoginRedirectEntryPoint loginRedirectEntryPoint;

    @Autowired
    private LoginSuccessHandler loginSuccessHandler;

    @Autowired
    private LoginFailureHandler loginFailureHandler;

    @Autowired
    private AppLogoutSuccessHandler logoutSuccessHandler;

    private static AccessDeniedHandlerImpl forbiddenPageHandler() {
        AccessDeniedHandlerImpl handler = new AccessDeniedHandlerImpl();
        handler.setErrorPage("/pasteleria/error/forbidden");
        return handler;
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(auth -> auth.anyRequest().access(routeAccess))
                // The API answers with a status; a browser is sent to the login form. Registered
                // here (before formLogin's own default) so these two win; a single explicit
                // authenticationEntryPoint(...) would make the mappings be ignored.
                .exceptionHandling(e -> e
                        .defaultAuthenticationEntryPointFor(new Http403ForbiddenEntryPoint(),
                                PathPatternRequestMatcher.withDefaults().matcher("/api/**"))
                        .defaultAuthenticationEntryPointFor(loginRedirectEntryPoint, AnyRequestMatcher.INSTANCE)
                        // The web gets the 403 page (forward); the API gets a bare 403 (RF-28).
                        // Mappings only apply while no explicit accessDeniedHandler(...) is set.
                        .defaultAccessDeniedHandlerFor(new AccessDeniedHandlerImpl(),
                                PathPatternRequestMatcher.withDefaults().matcher("/api/**"))
                        .defaultAccessDeniedHandlerFor(forbiddenPageHandler(), AnyRequestMatcher.INSTANCE))
                .csrf(csrf -> csrf.disable())
                // Anchored on CsrfFilter (still present in the chain's order when CSRF is off).
                .addFilterBefore(new AuthenticatedLoginRedirectFilter(), CsrfFilter.class)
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
