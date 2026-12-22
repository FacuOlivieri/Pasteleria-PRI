package com.pasteleriaPri.Pasteleria.helpers;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderRequestDTO;
import com.pasteleriaPri.Pasteleria.entity.Cart;
import com.pasteleriaPri.Pasteleria.entity.ProductBox;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

public class Validator {

    /** Most units of one product a cart or an order can hold. */
    public static final int MAX_QUANTITY_PER_PRODUCT = 100;

    private static final Pattern UPPERCASE = Pattern.compile("[A-Z]");
    private static final Pattern LOWERCASE = Pattern.compile("[a-z]");
    private static final Pattern DIGIT = Pattern.compile("[0-9]");
    private static final Pattern SPECIAL_CHAR = Pattern.compile("[^A-Za-z0-9]");
    private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@]+");

    static final int MAX_PASSWORD_BYTES = 72;
    static final String PASSWORD_REQUIRED = "La contraseña es obligatoria.";
    static final String PASSWORD_TOO_LONG = "La contraseña es demasiado larga (máximo 72 caracteres sin acentos).";
    static final String PASSWORD_TOO_WEAK = "La contraseña debe tener al menos 8 caracteres e incluir una mayúscula, una minúscula, un número y un carácter especial.";

    static final String PRICE_REQUIRED = "El precio es obligatorio.";
    static final String PRICE_POSITIVE = "El precio debe ser mayor a 0.";
    static final String PRICE_DECIMALS = "El precio no puede tener más de 2 decimales.";
    static final String PRICE_MAX = "El precio no puede superar $ 99.999.999,99.";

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

    /** Registration = profile data + password. */
    public static List<String> validateClientRegistration(ClientDTO clientDTO) {
        List<String> errors = validateClientData(clientDTO);
        passwordError(clientDTO.getPasswordDTO()).ifPresent(errors::add);
        return errors;
    }

    /** Required profile fields only; never looks at the password (used by profile update). */
    public static List<String> validateClientData(ClientDTO clientDTO) {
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

        return errors;
    }

    /** First failing password rule (blank -> too long -> weak), or empty. Never trims the input. */
    public static Optional<String> passwordError(String rawPassword) {
        if (isBlank(rawPassword)) {
            return Optional.of(PASSWORD_REQUIRED);
        }
        if (exceedsMaxPasswordBytes(rawPassword)) {
            return Optional.of(PASSWORD_TOO_LONG);
        }
        if (!validatePassword(rawPassword)) {
            return Optional.of(PASSWORD_TOO_WEAK);
        }
        return Optional.empty();
    }

    /** BCrypt only uses the first 72 bytes, so longer inputs must be rejected before encode/matches. */
    public static boolean exceedsMaxPasswordBytes(String rawPassword) {
        return rawPassword != null && rawPassword.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES;
    }

    /** First failing delivery-data rule of an order, or empty. The address arrives already joined. */
    public static Optional<String> orderDataError(OrderRequestDTO order) {
        if (isBlank(order.getRecipientNameDTO())) {
            return Optional.of("El nombre de quien recibe es obligatorio.");
        }
        if (isBlank(order.getRecipientEmailDTO())) {
            return Optional.of("El email es obligatorio.");
        }
        if (!isValidEmail(order.getRecipientEmailDTO())) {
            return Optional.of("El email no es válido.");
        }
        if (isBlank(order.getRecipientPhoneDTO())) {
            return Optional.of("El teléfono es obligatorio.");
        }
        if (isBlank(order.getDestinationAddressDTO())) {
            return Optional.of("La dirección es obligatoria.");
        }
        return Optional.empty();
    }

    /** First failing price rule, or empty when the price is valid. */
    public static Optional<String> priceError(BigDecimal price) {
        if (price == null) {
            return Optional.of(PRICE_REQUIRED);
        }
        if (price.signum() <= 0) {
            return Optional.of(PRICE_POSITIVE);
        }
        if (!Money.hasAtMostTwoDecimals(price)) {
            return Optional.of(PRICE_DECIMALS);
        }
        if (price.compareTo(Money.MAX_AMOUNT) > 0) {
            return Optional.of(PRICE_MAX);
        }
        return Optional.empty();
    }

    public static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /** Loose on purpose: registration accepts any non-blank email, so this only rejects obvious typos. */
    public static boolean isValidEmail(String email) {
        return email != null && EMAIL.matcher(email).matches();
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
