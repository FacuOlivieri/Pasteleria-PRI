package com.pasteleriaPri.Pasteleria.helpers;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.dto.LoginFormDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderDTO;
import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.Order;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class MapperTest {

    private static final String SECRET = "S3cret-Value!";

    private Client clientWithHash() {
        return Client.builder()
                .idClient(1L)
                .username("Facu")
                .email("facu@gmail.com")
                .password(SECRET)
                .build();
    }

    @Test
    void toClientDTODoesNotCopyThePassword() {
        ClientDTO dto = Mapper.toClientDTO(clientWithHash());

        assertNull(dto.getPasswordDTO());
        assertEquals("facu@gmail.com", dto.getEmailDTO());
    }

    @Test
    void toOrderDTONestedClientHasNoPassword() {
        Order order = new Order();
        order.setClient(clientWithHash());

        OrderDTO dto = Mapper.toOrderDTO(order);

        assertNull(dto.getClientDTO().getPasswordDTO());
    }

    @Test
    void toClientStillReadsTheInputPassword() {
        ClientDTO dto = ClientDTO.builder().emailDTO("a@b.com").passwordDTO(SECRET).build();

        assertEquals(SECRET, Mapper.toClient(dto).getPassword());
    }

    @Test
    void clientDTOToStringDoesNotPrintThePassword() {
        ClientDTO dto = ClientDTO.builder().emailDTO("a@b.com").passwordDTO(SECRET).build();

        assertFalse(dto.toString().contains(SECRET));
    }

    @Test
    void loginFormDTOToStringDoesNotPrintThePassword() {
        LoginFormDTO dto = LoginFormDTO.builder().emailDTO("a@b.com").passwordDTO(SECRET).build();

        assertFalse(dto.toString().contains(SECRET));
    }
}
