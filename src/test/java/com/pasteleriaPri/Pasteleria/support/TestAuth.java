package com.pasteleriaPri.Pasteleria.support;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.helpers.Mapper;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;

/**
 * Authenticates a MockMvc request the way the real login does: the principal is a
 * {@link ClientDTO} (what the controllers read with @AuthenticationPrincipal) and the
 * authority is ROLE_ADMIN or ROLE_CLIENT. Spring's own user(...) would put a User there.
 */
public final class TestAuth {

    private TestAuth() {
    }

    public static RequestPostProcessor admin() {
        return as(dto(1L, "Admin", "admin@test.com", ClientRole.ADMIN));
    }

    public static RequestPostProcessor client() {
        return as(dto(2L, "Ana", "client@test.com", ClientRole.CLIENT));
    }

    /** Authenticates as an account already saved in the test database (real id). */
    public static RequestPostProcessor asClient(Client saved) {
        return as(Mapper.toClientDTO(saved));
    }

    /** An account with a null role: authenticated, no authority (RF-13). */
    public static RequestPostProcessor noRole() {
        ClientDTO principal = dto(3L, "Sinrol", "norole@test.com", null);
        return SecurityMockMvcRequestPostProcessors.authentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of()));
    }

    private static ClientDTO dto(Long id, String name, String email, ClientRole role) {
        return ClientDTO.builder().idClientDTO(id).usernameDTO(name).emailDTO(email).roleDTO(role).build();
    }

    private static RequestPostProcessor as(ClientDTO principal) {
        ClientRole role = principal.getRoleDTO() == null ? ClientRole.CLIENT : principal.getRoleDTO();
        return SecurityMockMvcRequestPostProcessors.authentication(new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }
}
