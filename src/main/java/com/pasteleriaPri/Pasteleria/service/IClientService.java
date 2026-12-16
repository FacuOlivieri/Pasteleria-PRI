package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import java.util.List;
import java.util.Optional;

public interface IClientService {
    ClientDTO save(ClientDTO clientDTO);
    Optional<ClientDTO> findById(Long id);
    List<ClientDTO> findAll();
    void deleteById(Long id);
    ClientDTO update(Long id, ClientDTO clientDTO);

    /** Current credentials version of the account; empty when the account does not exist. */
    Optional<Integer> findCredentialsVersion(Long id);

    /** True when an account already uses this email. */
    boolean emailExists(String email);

    /**
     * Resolves a sign-in attempt.
     *
     * @return the matching client, or empty if the email is unknown OR the
     *         password is wrong. The two cases are intentionally not
     *         distinguished - see the implementation.
     */
    Optional<ClientDTO> login(String email, String rawPassword);
}
