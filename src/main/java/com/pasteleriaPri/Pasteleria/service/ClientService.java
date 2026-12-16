package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.exception.DuplicateEmailException;
import com.pasteleriaPri.Pasteleria.exception.HasDependenciesException;
import com.pasteleriaPri.Pasteleria.exception.InvalidClientDataException;
import com.pasteleriaPri.Pasteleria.exception.NotFoundException;
import com.pasteleriaPri.Pasteleria.helpers.Mapper;
import com.pasteleriaPri.Pasteleria.helpers.Validator;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import com.pasteleriaPri.Pasteleria.repository.OrderRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.crossstore.ChangeSetPersister;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;


@Service
public class ClientService implements IClientService{

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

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
    public Optional<Integer> findCredentialsVersion(Long id) {
        return clientRepository.findCredentialsVersion(id);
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
        // Client.orders cascades ALL: without this check the orders would be deleted silently.
        if (orderRepository.existsByClientIdClient(id)) {
            throw new HasDependenciesException("Client has orders");
        }
        clientRepository.delete(client);
    }

    // Transactional so the entity stays managed and @DynamicUpdate writes only what changed,
    // even without open-in-view: a password reset running at the same time is not overwritten.
    @Override
    @Transactional
    public ClientDTO update(Long id, ClientDTO clientDTO) {
        Client foundClient = clientRepository.findById(id).orElseThrow(() -> new NotFoundException("Client not found"));

        // 400 before 409: invalid data wins, and nothing below runs until it passes.
        List<String> validationErrors = Validator.validateClientData(clientDTO);
        if (!validationErrors.isEmpty()) {
            throw new InvalidClientDataException(String.join(" ", validationErrors));
        }
        if (emailBelongsToAnotherClient(clientDTO.getEmailDTO(), foundClient)) {
            throw new DuplicateEmailException("Ya existe una cuenta con ese email");
        }

        // A link sent to the old address must stop working.
        if (!clientDTO.getEmailDTO().equals(foundClient.getEmail())) {
            foundClient.setResetTokenHash(null);
            foundClient.setResetExpiresAt(null);
        }
        foundClient.setUsername(clientDTO.getUsernameDTO());
        foundClient.setSurname(clientDTO.getSurnameDTO());
        foundClient.setEmail(clientDTO.getEmailDTO());
        foundClient.setCity(clientDTO.getCityDTO());
        foundClient.setAddress(clientDTO.getAddressDTO());
        foundClient.setPhone(clientDTO.getPhoneDTO());
        // Password and role are deliberately never touched here: a profile edit must not
        // change credentials or promote its own account.
        clientRepository.save(foundClient);

        return Mapper.toClientDTO(foundClient);
    }

    // Same exact-match lookup as registration (findByEmail): case-sensitive, no trim.
    private boolean emailBelongsToAnotherClient(String email, Client current) {
        return clientRepository.findByEmail(email)
                .filter(owner -> !owner.getIdClient().equals(current.getIdClient()))
                .isPresent();
    }
}
