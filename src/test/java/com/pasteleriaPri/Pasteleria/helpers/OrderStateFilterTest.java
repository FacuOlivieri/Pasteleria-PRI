package com.pasteleriaPri.Pasteleria.helpers;

import com.pasteleriaPri.Pasteleria.entity.OrderState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrderStateFilterTest {

    @ParameterizedTest
    @EnumSource(OrderState.class)
    void validNamesReturnTheirState(OrderState state) {
        assertEquals(Optional.of(state), OrderStateFilter.parse(state.name()));
        assertFalse(OrderStateFilter.isInvalid(state.name()));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void absentValuesMeanNoFilterAndAreNotInvalid(String raw) {
        assertEquals(Optional.empty(), OrderStateFilter.parse(raw));
        assertFalse(OrderStateFilter.isInvalid(raw));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PREPARATION", " preparation", "preparation ", "todos", "a,b", "<script>"})
    void anyOtherTextIsInvalid(String raw) {
        assertEquals(Optional.empty(), OrderStateFilter.parse(raw));
        assertTrue(OrderStateFilter.isInvalid(raw));
    }

    @Test
    void longTextIsInvalid() {
        String raw = "a".repeat(500);
        assertEquals(Optional.empty(), OrderStateFilter.parse(raw));
        assertTrue(OrderStateFilter.isInvalid(raw));
    }
}
