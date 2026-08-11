package com.pasteleriaPri.Pasteleria.helpers;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.entity.Cart;
import com.pasteleriaPri.Pasteleria.entity.ProductBox;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public class Validator {

    private static final Pattern UPPERCASE = Pattern.compile("[A-Z]");
    private static final Pattern LOWERCASE = Pattern.compile("[a-z]");
    private static final Pattern DIGIT = Pattern.compile("[0-9]");
    private static final Pattern SPECIAL_CHAR = Pattern.compile("[^A-Za-z0-9]");

    private static final Set<String> ALLOWED_IMAGE_CONTENT_TYPES = Set.of("image/jpeg", "image/png");
    private static final Set<String> ALLOWED_IMAGE_EXTENSIONS = Set.of(".jpg", ".jpeg", ".png");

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

    /**
     * Content-type is client-supplied and can be spoofed, so the extension is
     * checked too as defense in depth - not proof, just a second, cheap hurdle.
     */
    public static boolean validateImageFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return false;
        }

        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_IMAGE_CONTENT_TYPES.contains(contentType.toLowerCase(Locale.ROOT))) {
            return false;
        }

        String filename = file.getOriginalFilename();
        if (filename == null) {
            return false;
        }
        int dot = filename.lastIndexOf('.');
        if (dot < 0) {
            return false;
        }
        String extension = filename.substring(dot).toLowerCase(Locale.ROOT);
        return ALLOWED_IMAGE_EXTENSIONS.contains(extension);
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
