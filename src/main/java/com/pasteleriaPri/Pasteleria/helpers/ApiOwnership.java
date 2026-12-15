package com.pasteleriaPri.Pasteleria.helpers;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderDTO;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.exception.ForbiddenException;

/**
 * Pure ownership rules for the REST API (spec 004). "who" is the session principal; null is a
 * guest, and an account with a null role counts as a guest too. None of these methods reads the
 * database, so a refusal never reveals whether the resource exists.
 */
public final class ApiOwnership {

    private ApiOwnership() {
    }

    public static boolean canAccessClient(ClientDTO who, Long clientId) {
        return switch (roleOf(who)) {
            case ADMIN -> true;
            case CLIENT -> who.getIdClientDTO() != null && who.getIdClientDTO().equals(clientId);
            case null -> false;
        };
    }

    public static boolean canSeeOrder(ClientDTO who, OrderDTO order) {
        return switch (roleOf(who)) {
            case ADMIN -> true;
            case CLIENT -> order.getClientDTO() != null
                    && who.getIdClientDTO() != null
                    && who.getIdClientDTO().equals(order.getClientDTO().getIdClientDTO());
            case null -> false;
        };
    }

    /** RF-8 table: which client id a new order is placed under (null = guest order). */
    public static Long clientIdForNewOrder(ClientDTO who, Long requestedClientId) {
        return switch (roleOf(who)) {
            // The indicated client is validated by OrderService (404 if missing).
            case ADMIN -> requestedClientId != null ? requestedClientId : who.getIdClientDTO();
            case CLIENT -> {
                if (requestedClientId == null || requestedClientId.equals(who.getIdClientDTO())) {
                    yield who.getIdClientDTO();
                }
                throw new ForbiddenException("Cannot create an order for another client");
            }
            case null -> {
                if (requestedClientId == null) {
                    yield null;
                }
                throw new ForbiddenException("A guest cannot create an order for a client");
            }
        };
    }

    private static ClientRole roleOf(ClientDTO who) {
        return who == null ? null : who.getRoleDTO();
    }
}
