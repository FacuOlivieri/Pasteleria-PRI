package com.pasteleriaPri.Pasteleria.config;

import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DevDataSeederTest {

    private static final String ADMIN_EMAIL = "pastelera@pasteleriapri.com";
    private static final String ADMIN_PASSWORD = "Pasteleria1!";

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final DevDataSeeder seeder = new DevDataSeeder();

    @Mock
    private ClientRepository clientRepository;

    @Captor
    private ArgumentCaptor<Client> clientCaptor;

    @Test
    void seedAdminStoresTheHashedPassword() throws Exception {
        when(clientRepository.findByEmail(ADMIN_EMAIL)).thenReturn(Optional.empty());

        seeder.seedAdmin(clientRepository, passwordEncoder).run();

        verify(clientRepository).save(clientCaptor.capture());
        Client saved = clientCaptor.getValue();
        assertEquals(ClientRole.ADMIN, saved.getRole());
        assertNotEquals(ADMIN_PASSWORD, saved.getPassword());
        assertTrue(saved.getPassword().startsWith("$2"));
        assertTrue(passwordEncoder.matches(ADMIN_PASSWORD, saved.getPassword()));
    }

    @Test
    void seedAdminDoesNothingWhenTheEmailAlreadyExists() throws Exception {
        when(clientRepository.findByEmail(ADMIN_EMAIL)).thenReturn(Optional.of(new Client()));

        seeder.seedAdmin(clientRepository, passwordEncoder).run();

        verify(clientRepository, never()).save(any());
    }
}
