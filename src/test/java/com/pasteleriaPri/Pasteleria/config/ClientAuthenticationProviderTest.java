package com.pasteleriaPri.Pasteleria.config;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.service.IClientService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClientAuthenticationProviderTest {

    @Mock
    private IClientService clientService;

    @InjectMocks
    private ClientAuthenticationProvider provider;

    private static Authentication request(String email, String password) {
        return new UsernamePasswordAuthenticationToken(email, password);
    }

    private static ClientDTO client(ClientRole role) {
        return ClientDTO.builder().idClientDTO(1L).emailDTO("a@b.com").usernameDTO("Ana").roleDTO(role).build();
    }

    private void assertAuthenticatedAs(ClientDTO dto, String authority) {
        when(clientService.login("a@b.com", "Secret1!")).thenReturn(Optional.of(dto));

        Authentication result = provider.authenticate(request("a@b.com", "Secret1!"));

        assertTrue(result.isAuthenticated());
        assertSame(dto, result.getPrincipal());
        assertNull(((ClientDTO) result.getPrincipal()).getPasswordDTO());
        assertEquals(1, result.getAuthorities().size());
        assertEquals(authority, result.getAuthorities().iterator().next().getAuthority());
    }

    @Test
    void clientLoginGetsRoleClient() {
        assertAuthenticatedAs(client(ClientRole.CLIENT), "ROLE_CLIENT");
    }

    @Test
    void adminLoginGetsRoleAdmin() {
        assertAuthenticatedAs(client(ClientRole.ADMIN), "ROLE_ADMIN");
    }

    @Test
    void nullRoleIsAuthenticatedWithoutAuthorities() {
        ClientDTO dto = client(null);
        when(clientService.login("a@b.com", "Secret1!")).thenReturn(Optional.of(dto));

        Authentication result = provider.authenticate(request("a@b.com", "Secret1!"));

        assertTrue(result.isAuthenticated());
        assertSame(dto, result.getPrincipal());
        assertTrue(result.getAuthorities().isEmpty());
    }

    @Test
    void emptyLoginFailsWithBadCredentials() {
        when(clientService.login("a@b.com", "Wrong1!")).thenReturn(Optional.empty());

        assertThrows(BadCredentialsException.class, () -> provider.authenticate(request("a@b.com", "Wrong1!")));
    }

    @Test
    void blankOrNullInputFailsWithoutCallingTheService() {
        assertThrows(BadCredentialsException.class, () -> provider.authenticate(request("  ", "Secret1!")));
        assertThrows(BadCredentialsException.class, () -> provider.authenticate(request("a@b.com", " ")));
        assertThrows(BadCredentialsException.class, () -> provider.authenticate(request(null, "Secret1!")));
        assertThrows(BadCredentialsException.class, () -> provider.authenticate(request("a@b.com", null)));
        verifyNoInteractions(clientService);
    }

    @Test
    void passwordOf73BytesFailsLikeAnyOtherBadCredential() {
        String tooLong = "A".repeat(73);
        when(clientService.login("a@b.com", tooLong)).thenReturn(Optional.empty());

        BadCredentialsException ex = assertThrows(BadCredentialsException.class,
                () -> provider.authenticate(request("a@b.com", tooLong)));

        assertEquals("Bad credentials", ex.getMessage());
    }

    @Test
    void supportsOnlyUsernamePasswordTokens() {
        assertTrue(provider.supports(UsernamePasswordAuthenticationToken.class));
        assertFalse(provider.supports(Authentication.class));
    }
}
