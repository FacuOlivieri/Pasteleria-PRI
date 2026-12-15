package com.pasteleriaPri.Pasteleria.controller.rest;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.exception.ForbiddenException;
import com.pasteleriaPri.Pasteleria.exception.NotFoundException;
import com.pasteleriaPri.Pasteleria.helpers.ApiOwnership;
import com.pasteleriaPri.Pasteleria.service.IClientService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping ("/api/pasteleria/client")
public class ClientRestController {

    @Autowired
    private IClientService clientService;


    @PostMapping("/create")
    public ResponseEntity<ClientDTO> createClient(@RequestBody ClientDTO clientDTO) {
        ClientDTO newClientDTO = clientService.save(clientDTO);
        return ResponseEntity.created(URI.create("/api/pasteleria/client")).body(newClientDTO);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Optional<ClientDTO>> getClientById(@PathVariable Long id,
                                                             @AuthenticationPrincipal ClientDTO who) {
        requireAccess(who, id);
        Optional<ClientDTO> client = clientService.findById(id);

        if (client.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(clientService.findById(id));
    }

    @GetMapping
    public ResponseEntity<List<ClientDTO>> getAllClients() {

        List<ClientDTO> clientDTOs = clientService.findAll();
        if (clientDTOs.isEmpty()) {
            throw new NotFoundException("No clients found");
        }

        return ResponseEntity.ok(clientDTOs);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteClient(@PathVariable Long id) {
        if (clientService.findById(id).isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        clientService.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}")
    public ResponseEntity<ClientDTO> updateClient(@PathVariable Long id, @RequestBody ClientDTO clientDTO,
                                                  @AuthenticationPrincipal ClientDTO who) {
        requireAccess(who, id);
        return ResponseEntity.ok(clientService.update(id, clientDTO));
    }

    // Same 403 whether the other client exists or not: ownership never reads the database.
    private void requireAccess(ClientDTO who, Long id) {
        if (!ApiOwnership.canAccessClient(who, id)) {
            throw new ForbiddenException("Client " + id + " belongs to someone else");
        }
    }

}
