package com.pasteleriaPri.Pasteleria.helpers;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderDTO;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.exception.ForbiddenException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ApiOwnershipTest {

    private static final ClientDTO ADMIN = account(1L, ClientRole.ADMIN);
    private static final ClientDTO CLIENT = account(2L, ClientRole.CLIENT);
    private static final ClientDTO NO_ROLE = account(3L, null);

    private static ClientDTO account(Long id, ClientRole role) {
        return ClientDTO.builder().idClientDTO(id).roleDTO(role).build();
    }

    private static OrderDTO orderOf(ClientDTO owner) {
        return OrderDTO.builder().clientDTO(owner).build();
    }

    // ---- canAccessClient ----

    @Test
    void adminAccessesAnyClient() {
        assertThat(ApiOwnership.canAccessClient(ADMIN, 2L)).isTrue();
        assertThat(ApiOwnership.canAccessClient(ADMIN, 999L)).isTrue();
    }

    @Test
    void clientAccessesOnlyItself() {
        assertThat(ApiOwnership.canAccessClient(CLIENT, 2L)).isTrue();
        assertThat(ApiOwnership.canAccessClient(CLIENT, 1L)).isFalse();
        assertThat(ApiOwnership.canAccessClient(CLIENT, null)).isFalse();
    }

    @Test
    void guestAndNullRoleAccessNoClient() {
        assertThat(ApiOwnership.canAccessClient(null, 2L)).isFalse();
        assertThat(ApiOwnership.canAccessClient(NO_ROLE, 3L)).isFalse();
    }

    // ---- canSeeOrder ----

    @Test
    void adminSeesAnyOrderEvenGuestOnes() {
        assertThat(ApiOwnership.canSeeOrder(ADMIN, orderOf(CLIENT))).isTrue();
        assertThat(ApiOwnership.canSeeOrder(ADMIN, orderOf(null))).isTrue();
    }

    @Test
    void clientSeesOnlyItsOwnOrders() {
        assertThat(ApiOwnership.canSeeOrder(CLIENT, orderOf(CLIENT))).isTrue();
        assertThat(ApiOwnership.canSeeOrder(CLIENT, orderOf(ADMIN))).isFalse();
        assertThat(ApiOwnership.canSeeOrder(CLIENT, orderOf(null))).isFalse();
    }

    @Test
    void guestAndNullRoleSeeNoOrder() {
        assertThat(ApiOwnership.canSeeOrder(null, orderOf(CLIENT))).isFalse();
        assertThat(ApiOwnership.canSeeOrder(NO_ROLE, orderOf(NO_ROLE))).isFalse();
    }

    // ---- clientIdForNewOrder (RF-8 table) ----

    @Test
    void adminWithoutClientOrdersInOwnName() {
        assertThat(ApiOwnership.clientIdForNewOrder(ADMIN, null)).isEqualTo(1L);
    }

    @Test
    void adminWithClientOrdersForThatClient() {
        assertThat(ApiOwnership.clientIdForNewOrder(ADMIN, 2L)).isEqualTo(2L);
        assertThat(ApiOwnership.clientIdForNewOrder(ADMIN, 999L)).isEqualTo(999L);
    }

    @Test
    void clientWithoutClientOrOwnOrdersInOwnName() {
        assertThat(ApiOwnership.clientIdForNewOrder(CLIENT, null)).isEqualTo(2L);
        assertThat(ApiOwnership.clientIdForNewOrder(CLIENT, 2L)).isEqualTo(2L);
    }

    @Test
    void clientWithAnotherClientIsForbidden() {
        assertThatThrownBy(() -> ApiOwnership.clientIdForNewOrder(CLIENT, 1L))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void guestAndNullRoleWithoutClientMakeAGuestOrder() {
        assertThat(ApiOwnership.clientIdForNewOrder(null, null)).isNull();
        assertThat(ApiOwnership.clientIdForNewOrder(NO_ROLE, null)).isNull();
    }

    @Test
    void guestAndNullRoleWithClientAreForbidden() {
        assertThatThrownBy(() -> ApiOwnership.clientIdForNewOrder(null, 2L))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> ApiOwnership.clientIdForNewOrder(NO_ROLE, 3L))
                .isInstanceOf(ForbiddenException.class);
    }
}
