package com.pasteleriaPri.Pasteleria.helpers;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.entity.Cart;
import com.pasteleriaPri.Pasteleria.entity.ProductBox;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public class Validator {

    private static final Pattern UPPERCASE = Pattern.compile("[A-Z]");
    private static final Pattern LOWERCASE = Pattern.compile("[a-z]");
    private static final Pattern DIGIT = Pattern.compile("[0-9]");
    private static final Pattern SPECIAL_CHAR = Pattern.compile("[^A-Za-z0-9]");

    public static boolean validatePassword(String password) {
        if (password == null || password.length() < 8) {
            return false;
        }
        return UPPERCASE.matcher(password).find()
                && LOWERCASE.matcher(password).find()
                && DIGIT.matcher(password).find()
                && SPECIAL_CHAR.matcher(password).find();
    }

    public static List<String> validateClientRegistration(ClientDTO clientDTO) {
        List<String> errors = new ArrayList<>();

        if (isBlank(clientDTO.getUsernameDTO())) {
            errors.add("El nombre es obligatorio.");
        }
        if (isBlank(clientDTO.getSurnameDTO())) {
            errors.add("El apellido es obligatorio.");
        }
        if (isBlank(clientDTO.getEmailDTO())) {
            errors.add("El email es obligatorio.");
        }
        if (isBlank(clientDTO.getPhoneDTO())) {
            errors.add("El teléfono es obligatorio.");
        }
        if (isBlank(clientDTO.getAddressDTO())) {
            errors.add("La dirección es obligatoria.");
        }
        if (isBlank(clientDTO.getCityDTO())) {
            errors.add("La ciudad es obligatoria.");
        }
        if (isBlank(clientDTO.getPasswordDTO())) {
            errors.add("La contraseña es obligatoria.");
        } else if (!validatePassword(clientDTO.getPasswordDTO())) {
            errors.add("La contraseña debe tener al menos 8 caracteres e incluir una mayúscula, una minúscula, un número y un carácter especial.");
        }

        return errors;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    Boolean validatePaymentState(Boolean isPaid) {
        return null;
    }

    Boolean validateEmptyCart(Cart cart) {
        return null;
    }

    Boolean validateEmptyProductBox(ProductBox productBox) {
        return null;
    }
}
