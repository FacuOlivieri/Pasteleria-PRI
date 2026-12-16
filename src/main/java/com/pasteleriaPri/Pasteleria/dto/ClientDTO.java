package com.pasteleriaPri.Pasteleria.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.util.List;

@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class ClientDTO {

    // Mapped entity -> DTO only (see Mapper). The session needs it to know which
    // client is logged in; carrying it back the other way would turn save() into
    // an accidental update.
    private Long idClientDTO;

    private String usernameDTO;
    private String surnameDTO;
    private String addressDTO;
    private String cityDTO;
    private String phoneDTO;
    private String emailDTO;
    @ToString.Exclude
    private String passwordDTO;

    // Mapped entity -> DTO only, for the same reason as idClientDTO above but
    // with sharper teeth: a role that could travel DTO -> entity would let the
    // sign-up form choose its own privileges.
    private ClientRole roleDTO;

    // Mapped entity -> DTO only. The session keeps it to notice a password change;
    // it is internal, so the API never sends or accepts it.
    @JsonIgnore
    private Integer credentialsVersionDTO;

    private List<OrderDTO> ordersDTO;

}
