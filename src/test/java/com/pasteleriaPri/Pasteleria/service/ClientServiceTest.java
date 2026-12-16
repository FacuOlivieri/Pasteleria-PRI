package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.exception.DuplicateEmailException;
import com.pasteleriaPri.Pasteleria.exception.HasDependenciesException;
import com.pasteleriaPri.Pasteleria.exception.InvalidClientDataException;
import com.pasteleriaPri.Pasteleria.repository.OrderRepository;
import com.pasteleriaPri.Pasteleria.exception.NotFoundException;
import com.pasteleriaPri.Pasteleria.helpers.Mapper;
import com.pasteleriaPri.Pasteleria.helpers.Validator;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class ClientServiceTest {

    @Mock
    private ClientRepository clientRepoMock;

    @Mock
    private OrderRepository orderRepoMock;

    // Real encoder on purpose: a mocked one would let tests pass without any real hashing.
    @Spy
    private PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @InjectMocks
    private ClientService clientService;

    @Captor
    private ArgumentCaptor<Client> clientCaptor;


    @Test
    void createClient() {
        //Arrange
        ClientDTO clientDTO = ClientDTO.builder()
                .usernameDTO("Facundo")
                .surnameDTO("Lopez")
                .phoneDTO("15300200")
                .addressDTO("Jujuy 3030")
                .cityDTO("San Justo")
                .passwordDTO("Abcd1234!")
                .emailDTO("facu@gmail.com")
                .build();

        Client client = Client.builder().idClient(1L)
                .username("Facundo")
                .surname("Lopez")
                .email("facu@gmail.com")
                .password("Abcd1234!")
                .build();
        when(clientRepoMock.save(any(Client.class))).thenReturn(client);

        ClientDTO newClient = clientService.save(clientDTO);

        verify(clientRepoMock).save(clientCaptor.capture());
        assertNotNull(newClient);
        assertEquals("Facundo", clientCaptor.getValue().getUsername());
        assertEquals("Lopez", clientCaptor.getValue().getSurname());
        String stored = clientCaptor.getValue().getPassword();
        assertNotEquals("Abcd1234!", stored);
        assertTrue(passwordEncoder.matches("Abcd1234!", stored));
        assertEquals("facu@gmail.com", clientCaptor.getValue().getEmail());

    }

    @Test
    void saveSamePasswordTwiceProducesDifferentHashes() {
        ClientDTO clientDTO = ClientDTO.builder()
                .usernameDTO("Facundo")
                .surnameDTO("Lopez")
                .phoneDTO("15300200")
                .addressDTO("Jujuy 3030")
                .cityDTO("San Justo")
                .passwordDTO("Abcd1234!")
                .emailDTO("facu@gmail.com")
                .build();
        when(clientRepoMock.save(any(Client.class))).thenAnswer(inv -> inv.getArgument(0));

        clientService.save(clientDTO);
        clientService.save(clientDTO);

        verify(clientRepoMock, times(2)).save(clientCaptor.capture());
        String first = clientCaptor.getAllValues().get(0).getPassword();
        String second = clientCaptor.getAllValues().get(1).getPassword();
        // BCrypt salts each hash, so equal passwords must not produce equal stored values.
        assertNotEquals(first, second);
        assertTrue(passwordEncoder.matches("Abcd1234!", first));
        assertTrue(passwordEncoder.matches("Abcd1234!", second));
    }


    // --- update ------------------------------------------------------------

    private static final String OLD_HASH_SOURCE = "Oldpass1!";

    private Client clientWithHash(String hash) {
        return Client.builder()
                .idClient(1L)
                .username("Facundo")
                .surname("Lopez")
                .phone("1")
                .address("Old 1")
                .city("Old city")
                .password(hash)
                .email("facu@gmail.com")
                .role(ClientRole.ADMIN)
                .build();
    }

    private ClientDTO updateDto(String password) {
        return ClientDTO.builder()
                .usernameDTO("Fede")
                .surnameDTO("Gomez")
                .phoneDTO("15300200")
                .addressDTO("Jujuy 3030")
                .cityDTO("San Justo")
                .passwordDTO(password)
                .emailDTO("fede@gmail.com")
                .roleDTO(ClientRole.CLIENT)
                .build();
    }

    @Test
    void updateCopiesTheSixFieldsAndNeverTouchesPasswordOrRole() {
        String oldHash = passwordEncoder.encode(OLD_HASH_SOURCE);
        when(clientRepoMock.findById(1L)).thenReturn(Optional.of(clientWithHash(oldHash)));
        when(clientRepoMock.findByEmail("fede@gmail.com")).thenReturn(Optional.empty());
        clearInvocations(passwordEncoder);

        ClientDTO result = clientService.update(1L, updateDto("Newpass1!"));

        verify(clientRepoMock).save(clientCaptor.capture());
        Client saved = clientCaptor.getValue();
        assertEquals("Fede", saved.getUsername());
        assertEquals("Gomez", saved.getSurname());
        assertEquals("fede@gmail.com", saved.getEmail());
        assertEquals("15300200", saved.getPhone());
        assertEquals("Jujuy 3030", saved.getAddress());
        assertEquals("San Justo", saved.getCity());
        assertEquals(oldHash, saved.getPassword());
        assertEquals(ClientRole.ADMIN, saved.getRole());
        assertNull(result.getPasswordDTO());
        assertEquals(ClientRole.ADMIN, result.getRoleDTO());
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void updateIgnoresAnyPasswordInTheDto() {
        String[] passwords = {null, "", "   ", "weak", "Aa1!" + "x".repeat(69), "Valid1234!"};
        for (String password : passwords) {
            String oldHash = passwordEncoder.encode(OLD_HASH_SOURCE);
            when(clientRepoMock.findById(1L)).thenReturn(Optional.of(clientWithHash(oldHash)));
            when(clientRepoMock.findByEmail("fede@gmail.com")).thenReturn(Optional.empty());

            clientService.update(1L, updateDto(password));

            verify(clientRepoMock).save(clientCaptor.capture());
            assertEquals(oldHash, clientCaptor.getValue().getPassword());
            clearInvocations(clientRepoMock);
        }
    }

    @Test
    void updateWithMissingFieldsThrowsInvalidDataWithoutSavingOrModifying() {
        Client stored = clientWithHash("hash");
        when(clientRepoMock.findById(1L)).thenReturn(Optional.of(stored));
        ClientDTO dto = updateDto("Valid1234!");
        dto.setPhoneDTO(" ");
        dto.setCityDTO(null);

        InvalidClientDataException ex = assertThrows(InvalidClientDataException.class,
                () -> clientService.update(1L, dto));

        assertEquals(String.join(" ", Validator.validateClientData(dto)), ex.getMessage());
        verify(clientRepoMock, never()).save(any(Client.class));
        assertEquals("Facundo", stored.getUsername());
        assertEquals("facu@gmail.com", stored.getEmail());
    }

    @Test
    void updateWithMissingFieldsAndAnotherAccountsEmailReportsInvalidData() {
        when(clientRepoMock.findById(1L)).thenReturn(Optional.of(clientWithHash("hash")));
        ClientDTO dto = updateDto(null);
        dto.setUsernameDTO("");

        assertThrows(InvalidClientDataException.class, () -> clientService.update(1L, dto));

        verify(clientRepoMock, never()).findByEmail(anyString());
    }

    @Test
    void updateWithAnotherAccountsEmailThrowsDuplicateWithoutSaving() {
        Client stored = clientWithHash("hash");
        when(clientRepoMock.findById(1L)).thenReturn(Optional.of(stored));
        Client other = clientWithHash("other");
        other.setIdClient(2L);
        when(clientRepoMock.findByEmail("fede@gmail.com")).thenReturn(Optional.of(other));

        DuplicateEmailException ex = assertThrows(DuplicateEmailException.class,
                () -> clientService.update(1L, updateDto(null)));

        assertEquals("Ya existe una cuenta con ese email", ex.getMessage());
        verify(clientRepoMock, never()).save(any(Client.class));
        assertEquals("Facundo", stored.getUsername());
    }

    @Test
    void updateWithTheOwnEmailSaves() {
        Client stored = clientWithHash("hash");
        when(clientRepoMock.findById(1L)).thenReturn(Optional.of(stored));
        when(clientRepoMock.findByEmail("facu@gmail.com")).thenReturn(Optional.of(stored));
        ClientDTO dto = updateDto(null);
        dto.setEmailDTO("facu@gmail.com");

        clientService.update(1L, dto);

        verify(clientRepoMock).save(stored);
    }

    private Client clientWithPendingLink() {
        Client stored = clientWithHash("hash");
        stored.setResetTokenHash("token-hash");
        stored.setResetExpiresAt(Instant.now().plusSeconds(60));
        return stored;
    }

    @Test
    void updateWithAnotherEmailDropsThePendingResetLink() {
        Client stored = clientWithPendingLink();
        when(clientRepoMock.findById(1L)).thenReturn(Optional.of(stored));
        when(clientRepoMock.findByEmail("fede@gmail.com")).thenReturn(Optional.empty());

        clientService.update(1L, updateDto(null));

        assertNull(stored.getResetTokenHash());
        assertNull(stored.getResetExpiresAt());
    }

    @Test
    void updateKeepingTheEmailKeepsThePendingResetLink() {
        Client stored = clientWithPendingLink();
        when(clientRepoMock.findById(1L)).thenReturn(Optional.of(stored));
        when(clientRepoMock.findByEmail("facu@gmail.com")).thenReturn(Optional.of(stored));
        ClientDTO dto = updateDto(null);
        dto.setEmailDTO("facu@gmail.com");

        clientService.update(1L, dto);

        assertEquals("token-hash", stored.getResetTokenHash());
        assertNotNull(stored.getResetExpiresAt());
    }

    @Test
    void updateThrowsNotFoundForUnknownId() {
        when(clientRepoMock.findById(99L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> clientService.update(99L, updateDto("Newpass1!")));

        verify(clientRepoMock, never()).save(any(Client.class));
    }

    @Test
    void getClientById(){
        Client client = Client.builder()
                .idClient(1L)
                .username("Facundo")
                .surname("Lopez")
                .password("1234")
                .email("facu@gmail.com")
                .build();
        when(clientRepoMock.findById(1L)).thenReturn(Optional.of(client));

        Optional<Client> result = clientRepoMock.findById(1L);
        verify(clientRepoMock).findById(1L);
        verifyNoMoreInteractions(clientRepoMock);

        assertEquals("Facundo", result.get().getUsername());
        assertEquals("Lopez", result.get().getSurname());
        assertEquals("1234", result.get().getPassword());
        assertEquals("facu@gmail.com", result.get().getEmail());

    }

    @Test
    void getExceptionWhenClientNotFound(){
        assertThrows(NotFoundException.class, () -> clientService.findById(1L));
    }

    @Test
    void getAllClients(){
        Client client1 = new Client(1L,"Facu","Lopez","Jujuy 3030", "San Justo", "15300200","facu@gmail.com", "1234", ClientRole.CLIENT, null, null, null, null, null);
        Client client2 = new Client(2L,"Fede","Lopez","Jujuy 3030", "San Justo", "15450200","fede@gmail.com", "5263", ClientRole.CLIENT, null, null, null, null, null);
        when(clientRepoMock.findAll()).thenReturn(Arrays.asList(client1,client2));

        List<ClientDTO> lista = clientService.findAll();
        verify(clientRepoMock).findAll();
        verifyNoMoreInteractions(clientRepoMock);
        assertEquals("Facu", lista.get(0).getUsernameDTO());
        assertEquals("Lopez", lista.get(0).getSurnameDTO());
        assertEquals("Fede", lista.get(1).getUsernameDTO());
        assertEquals("15450200", lista.get(1).getPhoneDTO());
    }

    @Test
    void deleteClientSuccessfully(){
        Client client1 = new Client(1L,"Facu","Lopez","Jujuy 3030", "San Justo", "15300200","facu@gmail.com", "1234", ClientRole.CLIENT, null, null, null, null, null);
        when(clientRepoMock.findById(1L)).thenReturn(Optional.of(client1));
        when(orderRepoMock.existsByClientIdClient(1L)).thenReturn(false);

        clientService.deleteById(1L);

        verify(clientRepoMock).findById(1L);
        verify(clientRepoMock).delete(client1);
        verifyNoMoreInteractions(clientRepoMock);

    }

    @Test
    void deleteClientWithOrdersThrowsAndNeverDeletes() {
        Client client1 = new Client(1L,"Facu","Lopez","Jujuy 3030", "San Justo", "15300200","facu@gmail.com", "1234", ClientRole.CLIENT, null, null, null, null, null);
        when(clientRepoMock.findById(1L)).thenReturn(Optional.of(client1));
        when(orderRepoMock.existsByClientIdClient(1L)).thenReturn(true);

        assertThrows(HasDependenciesException.class, () -> clientService.deleteById(1L));

        verify(clientRepoMock, never()).delete(any());
        verify(clientRepoMock, never()).deleteById(any());
    }

    @Test
    void deleteUnknownClientThrowsNotFound() {
        when(clientRepoMock.findById(1L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> clientService.deleteById(1L));

        verify(clientRepoMock, never()).delete(any());
    }

    // --- login -------------------------------------------------------------
    // Fixtures store a real BCrypt hash, as the database does after save().

    private static final String LOGIN_PASSWORD = "Abcd1234!";

    private Client storedClient(String storedPassword, ClientRole role) {
        return new Client(7L,"Facu","Lopez","Jujuy 3030","San Justo","15300200","facu@gmail.com", storedPassword, role, null, null, null, null, null);
    }

    private void stubClientWithPassword(String rawPassword) {
        stubClient(rawPassword, ClientRole.CLIENT);
    }

    private void stubClient(String rawPassword, ClientRole role) {
        // Encode outside when(...): calling the spy inside it breaks Mockito's stubbing.
        Client client = storedClient(passwordEncoder.encode(rawPassword), role);
        when(clientRepoMock.findByEmail("facu@gmail.com")).thenReturn(Optional.of(client));
    }

    @Test
    void loginSucceedsWhenEmailAndPasswordMatch(){
        stubClientWithPassword(LOGIN_PASSWORD);

        Optional<ClientDTO> result = clientService.login("facu@gmail.com", LOGIN_PASSWORD);

        verify(clientRepoMock).findByEmail("facu@gmail.com");
        verifyNoMoreInteractions(clientRepoMock);

        assertTrue(result.isPresent());
        assertEquals("Facu", result.get().getUsernameDTO());
        // The id has to survive into the DTO or the session cannot identify who logged in.
        assertEquals(7L, result.get().getIdClientDTO());
        assertEquals(ClientRole.CLIENT, result.get().getRoleDTO());
    }

    @Test
    void loginKeepsTheAdminRole(){
        stubClient(LOGIN_PASSWORD, ClientRole.ADMIN);

        Optional<ClientDTO> result = clientService.login("facu@gmail.com", LOGIN_PASSWORD);

        assertTrue(result.isPresent());
        assertEquals(ClientRole.ADMIN, result.get().getRoleDTO());
    }

    @Test
    void loginFailsWhenPasswordIsWrong(){
        stubClientWithPassword(LOGIN_PASSWORD);

        Optional<ClientDTO> result = clientService.login("facu@gmail.com", "wrong-password");

        assertTrue(result.isEmpty());
    }

    @Test
    void loginFailsWhenTheStoredHashIsTypedAsPassword(){
        String hash = passwordEncoder.encode(LOGIN_PASSWORD);
        when(clientRepoMock.findByEmail("facu@gmail.com"))
                .thenReturn(Optional.of(storedClient(hash, ClientRole.CLIENT)));

        assertTrue(clientService.login("facu@gmail.com", hash).isEmpty());
    }

    @Test
    void loginFailsWhenCaseDiffers(){
        stubClientWithPassword(LOGIN_PASSWORD);

        assertTrue(clientService.login("facu@gmail.com", "aBCD1234!").isEmpty());
    }

    @Test
    void loginFailsWithEmptyOrNullPassword(){
        stubClientWithPassword(LOGIN_PASSWORD);

        assertTrue(clientService.login("facu@gmail.com", "").isEmpty());
        assertTrue(clientService.login("facu@gmail.com", null).isEmpty());
    }

    @Test
    void loginDoesNotTrimThePassword(){
        stubClientWithPassword(LOGIN_PASSWORD + "  ");

        assertTrue(clientService.login("facu@gmail.com", LOGIN_PASSWORD).isEmpty());
        assertTrue(clientService.login("facu@gmail.com", LOGIN_PASSWORD + "  ").isPresent());
    }

    @Test
    void loginRejectsPasswordOver72BytesEvenWhenItsFirst72BytesMatch(){
        // BCrypt only reads the first 72 bytes, so without the guard this would log in.
        String seventyTwoBytes = "Aa1!" + "x".repeat(68);
        stubClientWithPassword(seventyTwoBytes);

        Optional<ClientDTO> result = assertDoesNotThrow(
                () -> clientService.login("facu@gmail.com", seventyTwoBytes + "extra"));

        assertTrue(result.isEmpty());
        verify(passwordEncoder, never()).matches(eq(seventyTwoBytes + "extra"), anyString());
    }

    @Test
    void loginFailsForLegacyPlainTextPassword(){
        when(clientRepoMock.findByEmail("facu@gmail.com"))
                .thenReturn(Optional.of(storedClient(LOGIN_PASSWORD, ClientRole.CLIENT)));

        assertTrue(clientService.login("facu@gmail.com", LOGIN_PASSWORD).isEmpty());
    }

    @Test
    void loginFailsWhenEmailIsUnknown(){
        when(clientRepoMock.findByEmail("nobody@gmail.com")).thenReturn(Optional.empty());

        Optional<ClientDTO> result = clientService.login("nobody@gmail.com", LOGIN_PASSWORD);

        // Empty, and NOT an exception: an unknown email and a wrong password must be
        // indistinguishable to the caller, otherwise the login form doubles as a way
        // to discover which addresses are registered.
        assertTrue(result.isEmpty());
    }

    // --- duplicate email ---------------------------------------------------

    @Test
    void saveRejectsDuplicateEmail(){
        Client existing = new Client(1L,"Facu","Lopez","Jujuy 3030","San Justo","15300200","facu@gmail.com","1234", ClientRole.CLIENT, null, null, null, null, null);
        when(clientRepoMock.findByEmail("facu@gmail.com")).thenReturn(Optional.of(existing));

        ClientDTO clientDTO = ClientDTO.builder()
                .usernameDTO("Otro")
                .surnameDTO("Cliente")
                .emailDTO("facu@gmail.com")
                .phoneDTO("15450200")
                .addressDTO("Jujuy 3030")
                .cityDTO("San Justo")
                .passwordDTO("Abcd5678!")
                .build();

        assertThrows(DuplicateEmailException.class, () -> clientService.save(clientDTO));

        // The point of the guard: nothing reaches the database.
        verify(clientRepoMock, never()).save(any(Client.class));
    }

    @Test
    void emailExistsReflectsTheRepository(){
        when(clientRepoMock.findByEmail("facu@gmail.com"))
                .thenReturn(Optional.of(new Client(1L,"Facu","Lopez",null,null,null,"facu@gmail.com","1234", ClientRole.CLIENT, null, null, null, null, null)));

        assertTrue(clientService.emailExists("facu@gmail.com"));
    }

}



