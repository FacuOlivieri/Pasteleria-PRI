package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.exception.InvalidClientDataException;
import com.pasteleriaPri.Pasteleria.helpers.HourlyCap;
import com.pasteleriaPri.Pasteleria.helpers.ResetTokens;
import com.pasteleriaPri.Pasteleria.helpers.Validator;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import jakarta.mail.MessagingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Optional;

@Service
public class PasswordResetService implements IPasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private IEmailService emailService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    // From configuration, never from the request: the Host header is attacker-controlled.
    @Value("${app.base-url}")
    private String baseUrl;

    private HourlyCap hourlyCap;

    @Value("${app.password-reset.max-emails-per-hour}")
    void setMaxEmailsPerHour(int maxEmailsPerHour) {
        hourlyCap = new HourlyCap(maxEmailsPerHour);
    }

    // The whole method is async: even the database write would reveal through timing that the account exists.
    @Async
    @Override
    public void requestReset(String email) {
        clientRepository.findByEmail(email)
                .filter(client -> client.getRole() == ClientRole.CLIENT)
                .ifPresent(this::issueAndSendLink);
    }

    @Override
    public boolean isLinkValid(String token) {
        return findLinkOwner(token).isPresent();
    }

    // Not @Transactional on purpose: consumeResetToken commits on its own, so the change is
    // already saved when the notice goes out and nothing about the email can undo it.
    @Override
    public boolean resetPassword(String token, String password, String confirm) {
        Optional<Client> owner = findLinkOwner(token);
        if (owner.isEmpty()) {
            return false;
        }
        checkNewPassword(password, confirm);

        Client client = owner.get();
        int changed = clientRepository.consumeResetToken(client.getIdClient(), ResetTokens.hash(token),
                passwordEncoder.encode(password), Instant.now());
        if (changed == 0) {
            // Another request spent the link first.
            return false;
        }
        sendChangedNotice(client);
        return true;
    }

    private Optional<Client> findLinkOwner(String token) {
        if (Validator.isBlank(token)) {
            return Optional.empty();
        }
        Instant now = Instant.now();
        return clientRepository.findByResetTokenHash(ResetTokens.hash(token))
                .filter(client -> client.getRole() == ClientRole.CLIENT)
                .filter(client -> client.getResetExpiresAt() != null && client.getResetExpiresAt().isAfter(now));
    }

    private void checkNewPassword(String password, String confirm) {
        Validator.passwordError(password).ifPresent(error -> {
            throw new InvalidClientDataException(error);
        });
        if (!password.equals(confirm)) {
            throw new InvalidClientDataException("Las contraseñas no coinciden.");
        }
    }

    private void sendChangedNotice(Client client) {
        try {
            emailService.sendPasswordChanged(client.getEmail());
        } catch (MessagingException | RuntimeException e) {
            log.error("Could not send the password changed email for client {}: {}",
                    client.getIdClient(), e.getClass().getName());
        }
    }

    private void issueAndSendLink(Client client) {
        Instant now = Instant.now();
        // Checked before storing, so that the previous link stays valid.
        if (!hourlyCap.tryAcquire(now)) {
            log.warn("Hourly limit of password reset emails reached; none sent for client {}", client.getIdClient());
            return;
        }
        String token = ResetTokens.newToken();
        if (clientRepository.issueResetToken(client.getIdClient(), ResetTokens.hash(token), now) == 0) {
            // Requested moments ago: no email goes out, so it must not count against the limit.
            hourlyCap.release();
            return;
        }
        sendLink(client, token);
    }

    private void sendLink(Client client, String token) {
        // A trailing slash in the setting would give "//pasteleria", which the firewall rejects.
        String url = baseUrl.replaceAll("/+$", "") + "/pasteleria/password/reset?token=" + token;
        try {
            // To the stored address, never the typed one: the database may treat different texts as equal.
            emailService.sendPasswordReset(client.getEmail(), url);
        } catch (MessagingException | RuntimeException e) {
            // Only the exception type: its message or stack trace may quote the link.
            log.error("Could not send the password reset email for client {}: {}",
                    client.getIdClient(), e.getClass().getName());
        }
    }
}
