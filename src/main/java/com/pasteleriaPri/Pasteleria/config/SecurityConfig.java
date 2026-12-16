package com.pasteleriaPri.Pasteleria.config;

import com.pasteleriaPri.Pasteleria.service.IClientService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.savedrequest.NullRequestCache;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;

/**
 * Wires the security chain. Who may open what is decided only in RouteAccess.
 * CSRF is required only where CsrfRequiredMatcher says so.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final String LOGIN_URL = "/pasteleria/login";
    private static final String LOGOUT_URL = "/pasteleria/logout";

    @Autowired
    private RouteAccess routeAccess;

    @Autowired
    private IClientService clientService;

    @Autowired
    private CsrfRequiredMatcher csrfRequiredMatcher;

    @Autowired
    private LoginRedirectEntryPoint loginRedirectEntryPoint;

    @Autowired
    private ApiAuthenticationEntryPoint apiAuthenticationEntryPoint;

    @Autowired
    private ApiAccessDeniedHandler apiAccessDeniedHandler;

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
                        .defaultAuthenticationEntryPointFor(apiAuthenticationEntryPoint,
                                PathPatternRequestMatcher.withDefaults().matcher("/api/**"))
                        .defaultAuthenticationEntryPointFor(loginRedirectEntryPoint, AnyRequestMatcher.INSTANCE)
                        // The web gets the 403 page (forward); the API gets the JSON error.
                        // Mappings only apply while no explicit accessDeniedHandler(...) is set.
                        .defaultAccessDeniedHandlerFor(apiAccessDeniedHandler,
                                PathPatternRequestMatcher.withDefaults().matcher("/api/**"))
                        .defaultAccessDeniedHandlerFor(forbiddenPageHandler(), AnyRequestMatcher.INSTANCE))
                // Token kept in the session (RNF-2: never in a URL); required only where the matcher says.
                .csrf(csrf -> csrf
                        .csrfTokenRepository(new HttpSessionCsrfTokenRepository())
                        .requireCsrfProtectionMatcher(csrfRequiredMatcher))
                // Right after the context is loaded: a stale session is a guest for every filter that follows.
                .addFilterAfter(new CredentialsVersionFilter(clientService), SecurityContextHolderFilter.class)
                // Before CsrfFilter: a signed-in person at /pasteleria/login is redirected without a token check.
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
                // Not logoutUrl(): it matches every HTTP method; POST only here (the matcher exempts it from CSRF).
                .logout(logout -> logout
                        .logoutRequestMatcher(PathPatternRequestMatcher.withDefaults()
                                .matcher(HttpMethod.POST, LOGOUT_URL))
                        .invalidateHttpSession(true)
                        .logoutSuccessHandler(logoutSuccessHandler));
        return http.build();
    }
}
