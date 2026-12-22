package com.pasteleriaPri.Pasteleria.config;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.helpers.LoginAttemptLimiter;
import com.pasteleriaPri.Pasteleria.helpers.Validator;
import com.pasteleriaPri.Pasteleria.service.IClientService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Authenticates by email and password through IClientService.login, which keeps the
 * null / over-72-bytes guards. Every failure is the same BadCredentialsException so
 * the result never reveals whether the email exists. Too many attempts on one email fail
 * the same way, even with the right password.
 */
@Component
public class ClientAuthenticationProvider implements AuthenticationProvider {

    private static final String BAD_CREDENTIALS = "Bad credentials";

    @Autowired
    private IClientService clientService;

    private final LoginAttemptLimiter attemptLimiter = new LoginAttemptLimiter(20, Duration.ofMinutes(15));

    @Override
    public Authentication authenticate(Authentication authentication) {
        String email = authentication.getName();
        Object credentials = authentication.getCredentials();
        String password = credentials == null ? null : credentials.toString();

        if (Validator.isBlank(email) || Validator.isBlank(password)) {
            throw new BadCredentialsException(BAD_CREDENTIALS);
        }
        if (!attemptLimiter.tryAcquire(email, Instant.now())) {
            throw new BadCredentialsException(BAD_CREDENTIALS);
        }
        ClientDTO client = clientService.login(email, password)
                .orElseThrow(() -> new BadCredentialsException(BAD_CREDENTIALS));
        attemptLimiter.reset(email);

        return UsernamePasswordAuthenticationToken.authenticated(client, null, authoritiesOf(client));
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }

    // A null role (old accounts) is authenticated with no authority: neither CLIENT nor ADMIN (RF-13).
    private static List<SimpleGrantedAuthority> authoritiesOf(ClientDTO client) {
        ClientRole role = client.getRoleDTO();
        return role == null ? List.of() : List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }
}
