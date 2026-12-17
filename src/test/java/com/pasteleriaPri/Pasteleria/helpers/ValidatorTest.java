package com.pasteleriaPri.Pasteleria.helpers;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class ValidatorTest {

    private static final String REQUIRED = "La contraseña es obligatoria.";
    private static final String TOO_LONG = "La contraseña es demasiado larga (máximo 72 caracteres sin acentos).";
    private static final String TOO_WEAK = "La contraseña debe tener al menos 8 caracteres e incluir una mayúscula, una minúscula, un número y un carácter especial.";

    // Strong prefix "Abcd1!" (6 bytes) padded with ASCII to reach an exact byte count.
    private static String strongOfBytes(int bytes) {
        return "Abcd1!" + "a".repeat(bytes - 6);
    }

    @Test
    void passwordError_nullOrEmpty_isRequired() {
        assertEquals(Optional.of(REQUIRED), Validator.passwordError(null));
        assertEquals(Optional.of(REQUIRED), Validator.passwordError(""));
    }

    @Test
    void passwordError_onlySpacesOver72Bytes_isRequiredNotTooLong() {
        assertEquals(Optional.of(REQUIRED), Validator.passwordError(" ".repeat(100)));
    }

    @Test
    void passwordError_exactly72Bytes_isAccepted() {
        String password = strongOfBytes(72);
        assertEquals(72, password.getBytes(StandardCharsets.UTF_8).length);
        assertEquals(Optional.empty(), Validator.passwordError(password));
    }

    @Test
    void passwordError_73Bytes_isTooLong() {
        assertEquals(Optional.of(TOO_LONG), Validator.passwordError(strongOfBytes(73)));
    }

    @Test
    void passwordError_accentsWithinCharsButOverBytes_isTooLong() {
        String password = "Abcd1!" + "ñ".repeat(40); // 46 chars, 86 bytes
        assertTrue(password.length() <= 72);
        assertEquals(Optional.of(TOO_LONG), Validator.passwordError(password));
    }

    @Test
    void passwordError_longAndWeak_onlyReportsTooLong() {
        assertEquals(Optional.of(TOO_LONG), Validator.passwordError("a".repeat(80)));
    }

    @Test
    void passwordError_weak_isTooWeak() {
        assertEquals(Optional.of(TOO_WEAK), Validator.passwordError("abcd1234"));
    }

    @Test
    void passwordError_surroundingSpaces_areNotTrimmed() {
        // Without trimming, 70 bytes + 2 spaces = 72 accepted; one more space makes it 73 and too long.
        String core = strongOfBytes(70);
        assertEquals(Optional.empty(), Validator.passwordError(" " + core + " "));
        assertEquals(Optional.of(TOO_LONG), Validator.passwordError("  " + core + " "));
    }

    @Test
    void exceedsMaxPasswordBytes_handlesNullAndBoundary() {
        assertFalse(Validator.exceedsMaxPasswordBytes(null));
        assertFalse(Validator.exceedsMaxPasswordBytes(strongOfBytes(72)));
        assertTrue(Validator.exceedsMaxPasswordBytes(strongOfBytes(73)));
    }

    @Test
    void isBlank_isPublic() {
        assertTrue(Validator.isBlank("   "));
        assertFalse(Validator.isBlank(" a "));
    }

    @Test
    void validateClientRegistration_tooLongPassword_reportsOnlyLengthMessage() {
        List<String> errors = Validator.validateClientRegistration(validClient("a".repeat(80)));
        assertEquals(List.of(TOO_LONG), errors);
    }

    @Test
    void validateClientRegistration_blankPassword_reportsRequired() {
        List<String> errors = Validator.validateClientRegistration(validClient(" ".repeat(100)));
        assertEquals(List.of(REQUIRED), errors);
    }

    @Test
    void validateClientRegistration_validClient_hasNoErrors() {
        assertTrue(Validator.validateClientRegistration(validClient(strongOfBytes(72))).isEmpty());
    }

    @Test
    void isValidEmail_acceptsSomethingAtSomething() {
        assertTrue(Validator.isValidEmail("ana@test.com"));
        assertTrue(Validator.isValidEmail("a@b"));
    }

    @Test
    void isValidEmail_rejectsEmptyOrBadlyFormed() {
        assertFalse(Validator.isValidEmail(null));
        assertFalse(Validator.isValidEmail(""));
        assertFalse(Validator.isValidEmail("   "));
        assertFalse(Validator.isValidEmail("ana"));
        assertFalse(Validator.isValidEmail("@test.com"));
        assertFalse(Validator.isValidEmail("ana@"));
        assertFalse(Validator.isValidEmail("ana@@test.com"));
        assertFalse(Validator.isValidEmail("ana perez@test.com"));
        assertFalse(Validator.isValidEmail(" ana@test.com "));
    }

    private static final List<String> ALL_FIELD_MESSAGES = List.of(
            "El nombre es obligatorio.", "El apellido es obligatorio.", "El email es obligatorio.",
            "El teléfono es obligatorio.", "La dirección es obligatoria.", "La ciudad es obligatoria.");

    @Test
    void validateClientData_missingFields_keepsTheTextsAndOrderOfRegistration() {
        assertEquals(ALL_FIELD_MESSAGES, Validator.validateClientData(ClientDTO.builder().build()));
    }

    @Test
    void validateClientData_doesNotAskForPassword() {
        assertTrue(Validator.validateClientData(validClient(null)).isEmpty());
        assertTrue(Validator.validateClientData(validClient("weak")).isEmpty());
    }

    @Test
    void validateClientRegistration_isFieldMessagesThenPasswordMessage() {
        List<String> expected = new java.util.ArrayList<>(ALL_FIELD_MESSAGES);
        expected.add(REQUIRED);
        assertEquals(expected, Validator.validateClientRegistration(ClientDTO.builder().build()));
    }

    private static final String PRICE_REQUIRED = "El precio es obligatorio.";
    private static final String PRICE_POSITIVE = "El precio debe ser mayor a 0.";
    private static final String PRICE_DECIMALS = "El precio no puede tener más de 2 decimales.";
    private static final String PRICE_MAX = "El precio no puede superar $ 99.999.999,99.";

    private static Optional<String> priceError(String price) {
        return Validator.priceError(new BigDecimal(price));
    }

    @Test
    void priceError_null_isRequired() {
        assertEquals(Optional.of(PRICE_REQUIRED), Validator.priceError(null));
    }

    @Test
    void priceError_zeroOrNegative_mustBePositive() {
        assertEquals(Optional.of(PRICE_POSITIVE), priceError("0"));
        assertEquals(Optional.of(PRICE_POSITIVE), priceError("0.00"));
        assertEquals(Optional.of(PRICE_POSITIVE), priceError("-5"));
    }

    @Test
    void priceError_negativeWithThreeDecimals_reportsPositiveFirst() {
        assertEquals(Optional.of(PRICE_POSITIVE), priceError("-0.001"));
    }

    @Test
    void priceError_moreThanTwoDecimals_isRejected() {
        assertEquals(Optional.of(PRICE_DECIMALS), priceError("0.001"));
        assertEquals(Optional.of(PRICE_DECIMALS), priceError("1234.5678"));
    }

    @Test
    void priceError_validPrices_areAccepted() {
        assertEquals(Optional.empty(), priceError("0.01"));
        assertEquals(Optional.empty(), priceError("10.500"));
        assertEquals(Optional.empty(), priceError("99999999.99"));
    }

    @Test
    void priceError_overTheMaximum_isRejected() {
        assertEquals(Optional.of(PRICE_MAX), priceError("100000000.00"));
    }

    @Test
    void priceError_overTheMaximumWithThreeDecimals_reportsDecimalsFirst() {
        assertEquals(Optional.of(PRICE_DECIMALS), priceError("100000000.001"));
    }

    private static ClientDTO validClient(String password) {
        return ClientDTO.builder()
                .usernameDTO("Ana")
                .surnameDTO("Perez")
                .emailDTO("ana@test.com")
                .phoneDTO("123")
                .addressDTO("Calle 1")
                .cityDTO("Rosario")
                .passwordDTO(password)
                .build();
    }
}
