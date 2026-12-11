package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.exception.DuplicateEmailException;
import com.pasteleriaPri.Pasteleria.exception.InvalidClientDataException;
import com.pasteleriaPri.Pasteleria.exception.NotFoundException;
import com.pasteleriaPri.Pasteleria.helpers.Mapper;
import com.pasteleriaPri.Pasteleria.helpers.Validator;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.crossstore.ChangeSetPersister;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.context.annotation.SessionScope;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;


@Service
@SessionScope
public class ClientService implements IClientService{

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private ClientDTO loggedClient;

    @Override
    public ClientDTO save(ClientDTO clientDTO) {
        List<String> validationErrors = Validator.validateClientRegistration(clientDTO);
        if (!validationErrors.isEmpty()) {
            throw new InvalidClientDataException(String.join(" ", validationErrors));
        }

        if (emailExists(clientDTO.getEmailDTO())) {
            throw new DuplicateEmailException("Ya existe una cuenta con ese email");
        }
        Client newClient = Mapper.toClient(clientDTO);
        // Only the BCrypt hash is persisted; validation above already ran on the raw value.
        newClient.setPassword(passwordEncoder.encode(clientDTO.getPasswordDTO()));

        // Set here, not carried from the DTO. Public registration always produces
        // a CLIENT; an ADMIN is made deliberately (the dev seeder, or SQL against
        // the real database), never by whatever arrived in a form post.
        newClient.setRole(ClientRole.CLIENT);

        return Mapper.toClientDTO(clientRepository.save(newClient));
    }

    @Override
    public boolean emailExists(String email) {
        return clientRepository.findByEmail(email).isPresent();
    }

    @Override
    public Optional<ClientDTO> login(String email, String rawPassword) {
        return clientRepository.findByEmail(email)
                // BCrypt silently ignores bytes past 72, so longer input must be rejected before matches.
                .filter(client -> rawPassword != null
                        && !Validator.exceedsMaxPasswordBytes(rawPassword)
                        && client.getPassword() != null
                        && passwordEncoder.matches(rawPassword, client.getPassword()))
                .map(Mapper::toClientDTO);
    }

    @Override
    public void recordLogin(ClientDTO clientDTO) {

        this.loggedClient = clientDTO == null ? null : ClientDTO.builder()
                .idClientDTO(clientDTO.getIdClientDTO())
                .usernameDTO(clientDTO.getUsernameDTO())
                .surnameDTO(clientDTO.getSurnameDTO())
                .emailDTO(clientDTO.getEmailDTO())
                .phoneDTO(clientDTO.getPhoneDTO())
                .addressDTO(clientDTO.getAddressDTO())
                .cityDTO(clientDTO.getCityDTO())
                // Without this the session copy would carry a null role and the
                // admin interceptor would never let the pastry shop in.
                .roleDTO(clientDTO.getRoleDTO())
                .build();
    }

    @Override
    public ClientDTO getLoggedClient() {
        return loggedClient;
    }

    @Override
    public void logout() {
        this.loggedClient = null;
    }

    @Override
    public Optional<ClientDTO> findById(Long id) {
        return Optional.of(clientRepository.findById(id).map(Mapper::toClientDTO).orElseThrow(() -> new NotFoundException("Client Not Found")));
    }

    @Override
    public List<ClientDTO> findAll() {
        List <Client> clients = clientRepository.findAll();
        List <ClientDTO> clientDTOs = new ArrayList<>();
        for (Client client : clients) {
            clientDTOs.add(Mapper.toClientDTO(client));
        }
        return clientDTOs;
    }

    @Override
    public void deleteById(Long id) {
        Client client = clientRepository.findById(id).orElseThrow(() -> new NotFoundException("Client not found"));
        clientRepository.delete(client);
    }

    @Override
    public ClientDTO update(Long id, ClientDTO clientDTO) {
        Client foundClient = clientRepository.findById(id).orElseThrow(() -> new NotFoundException("Client not found"));

        // Decide the password first: a rejected update must leave the found entity untouched.
        String newPassword = clientDTO.getPasswordDTO();
        String passwordToStore = foundClient.getPassword();
        if (!Validator.isBlank(newPassword)) {
            Validator.passwordError(newPassword).ifPresent(message -> {
                throw new InvalidClientDataException(message);
            });
            passwordToStore = passwordEncoder.encode(newPassword);
        }

        foundClient.setUsername(clientDTO.getUsernameDTO());
        foundClient.setSurname(clientDTO.getSurnameDTO());
        foundClient.setEmail(clientDTO.getEmailDTO());
        foundClient.setPassword(passwordToStore);
        foundClient.setCity(clientDTO.getCityDTO());
        foundClient.setAddress(clientDTO.getAddressDTO());
        foundClient.setPhone(clientDTO.getPhoneDTO());
        // Role is deliberately not updated here: an edit-profile form must not be
        // able to promote its own account.
        clientRepository.save(foundClient);

        return Mapper.toClientDTO(foundClient);
    }
}
