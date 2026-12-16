package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.exception.InvalidClientDataException;
import com.pasteleriaPri.Pasteleria.helpers.ResetTokens;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import jakarta.mail.MessagingException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.MailSendException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class PasswordResetServiceTest {

    private static final String STORED_EMAIL = "ana@mail.com";
    private static final String TYPED_EMAIL = "ANA@mail.com";
    private static final String LINK_PREFIX = "https://shop.test/pasteleria/password/reset?token=";

    @Mock
    private ClientRepository clientRepository;

    @Mock
    private IEmailService emailService;

    // Real encoder on purpose: a mocked one would let tests pass without any real hashing.
    @Spy
    private PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @InjectMocks
    private PasswordResetService passwordResetService;

    @Captor
    private ArgumentCaptor<String> urlCaptor;

    @Captor
    private ArgumentCaptor<String> hashCaptor;

    @BeforeEach
    void configure() {
        ReflectionTestUtils.setField(passwordResetService, "baseUrl", "https://shop.test");
        passwordResetService.setMaxEmailsPerHour(10);
    }

    private void accountExists(ClientRole role) {
        Client client = Client.builder().idClient(7L).email(STORED_EMAIL).role(role).build();
        when(clientRepository.findByEmail(TYPED_EMAIL)).thenReturn(Optional.of(client));
    }

    private void linkIsStored(Integer first, Integer... next) {
        when(clientRepository.issueResetToken(eq(7L), anyString(), any())).thenReturn(first, next);
    }

    @Test
    void requestReset_sendsTheLinkToTheStoredEmailAndStoresOnlyTheHash() throws MessagingException {
        accountExists(ClientRole.CLIENT);
        linkIsStored(1);

        passwordResetService.requestReset(TYPED_EMAIL);

        verify(emailService).sendPasswordReset(eq(STORED_EMAIL), urlCaptor.capture());
        verify(clientRepository).issueResetToken(eq(7L), hashCaptor.capture(), any());
        assertThat(urlCaptor.getValue()).startsWith(LINK_PREFIX);
        String token = urlCaptor.getValue().substring(LINK_PREFIX.length());
        assertThat(token).isNotBlank();
        assertThat(hashCaptor.getValue()).isEqualTo(ResetTokens.hash(token));
    }

    // "//pasteleria" would be rejected by the Spring Security firewall.
    @Test
    void requestReset_toleratesATrailingSlashInTheBaseUrl() throws MessagingException {
        ReflectionTestUtils.setField(passwordResetService, "baseUrl", "https://shop.test/");
        accountExists(ClientRole.CLIENT);
        linkIsStored(1);

        passwordResetService.requestReset(TYPED_EMAIL);

        verify(emailService).sendPasswordReset(eq(STORED_EMAIL), urlCaptor.capture());
        assertThat(urlCaptor.getValue()).startsWith(LINK_PREFIX);
    }

    @Test
    void requestReset_unknownEmail_sendsNothing() {
        when(clientRepository.findByEmail(TYPED_EMAIL)).thenReturn(Optional.empty());

        passwordResetService.requestReset(TYPED_EMAIL);

        verify(clientRepository, never()).issueResetToken(any(), any(), any());
        verifyNoInteractions(emailService);
    }

    @ParameterizedTest
    @NullSource
    @EnumSource(value = ClientRole.class, names = "ADMIN")
    void requestReset_adminOrNoRole_sendsNothing(ClientRole role) {
        accountExists(role);

        passwordResetService.requestReset(TYPED_EMAIL);

        verify(clientRepository, never()).issueResetToken(any(), any(), any());
        verifyNoInteractions(emailService);
    }

    @Test
    void requestReset_requestedLessThanTwoMinutesAgo_sendsNothing() {
        accountExists(ClientRole.CLIENT);
        linkIsStored(0);

        passwordResetService.requestReset(TYPED_EMAIL);

        verifyNoInteractions(emailService);
    }

    @Test
    void requestReset_repeatedRequest_doesNotSpendTheHourlyQuota() throws MessagingException {
        passwordResetService.setMaxEmailsPerHour(1);
        accountExists(ClientRole.CLIENT);
        linkIsStored(0, 1);

        passwordResetService.requestReset(TYPED_EMAIL);
        passwordResetService.requestReset(TYPED_EMAIL);

        verify(emailService).sendPasswordReset(eq(STORED_EMAIL), anyString());
    }

    @Test
    void requestReset_hourlyCapReached_keepsThePreviousLinkAndWarns(CapturedOutput output) {
        passwordResetService.setMaxEmailsPerHour(0);
        accountExists(ClientRole.CLIENT);

        passwordResetService.requestReset(TYPED_EMAIL);

        verify(clientRepository, never()).issueResetToken(any(), any(), any());
        verifyNoInteractions(emailService);
        assertThat(output).contains("WARN").contains("Hourly limit of password reset emails reached");
    }

    @Test
    void requestReset_messagingFailure_isLoggedWithoutTheSecret(CapturedOutput output) throws MessagingException {
        assertFailureIsLoggedWithoutTheSecret(output, url -> new MessagingException("rejected " + url));
    }

    @Test
    void requestReset_mailFailure_isLoggedWithoutTheSecret(CapturedOutput output) throws MessagingException {
        assertFailureIsLoggedWithoutTheSecret(output, url -> new MailSendException("rejected " + url));
    }

    private void assertFailureIsLoggedWithoutTheSecret(CapturedOutput output,
            java.util.function.Function<String, Exception> failure) throws MessagingException {
        accountExists(ClientRole.CLIENT);
        linkIsStored(1);
        // The worst case: the mail server quotes the link back in its error message.
        doAnswer(invocation -> {
            throw failure.apply(invocation.getArgument(1));
        }).when(emailService).sendPasswordReset(anyString(), urlCaptor.capture());

        passwordResetService.requestReset(TYPED_EMAIL);

        String token = urlCaptor.getValue().substring(LINK_PREFIX.length());
        assertThat(output).contains("ERROR").contains("Could not send the password reset email");
        assertThat(output).doesNotContain(token).doesNotContain(LINK_PREFIX);
    }

    // --- using the link ----------------------------------------------------

    private static final String TOKEN = "secret-token";
    private static final String NEW_PASSWORD = "Newpass1!";

    private void linkBelongsTo(ClientRole role, Instant expiresAt) {
        Client client = Client.builder().idClient(7L).email(STORED_EMAIL).role(role)
                .resetTokenHash(ResetTokens.hash(TOKEN)).resetExpiresAt(expiresAt).build();
        when(clientRepository.findByResetTokenHash(ResetTokens.hash(TOKEN))).thenReturn(Optional.of(client));
    }

    private void validLink() {
        linkBelongsTo(ClientRole.CLIENT, Instant.now().plusSeconds(60));
    }

    private void consumingChanges(int rows) {
        when(clientRepository.consumeResetToken(eq(7L), eq(ResetTokens.hash(TOKEN)), anyString(), any()))
                .thenReturn(rows);
    }

    private void verifyLinkNotSpent() {
        verify(clientRepository, never()).consumeResetToken(any(), any(), any(), any());
        verifyNoInteractions(emailService);
    }

    @Test
    void isLinkValid_liveLinkOfAClient() {
        validLink();

        assertThat(passwordResetService.isLinkValid(TOKEN)).isTrue();
    }

    @ParameterizedTest
    @NullAndEmptySource
    void missingToken_isInvalidWithoutQuerying(String token) {
        assertThat(passwordResetService.isLinkValid(token)).isFalse();
        assertThat(passwordResetService.resetPassword(token, NEW_PASSWORD, NEW_PASSWORD)).isFalse();
        verifyNoInteractions(clientRepository);
    }

    @Test
    void isLinkValid_unknownToken_isFalse() {
        assertThat(passwordResetService.isLinkValid("other")).isFalse();
    }

    @Test
    void expiredLink_isInvalidAndChangesNothing() {
        linkBelongsTo(ClientRole.CLIENT, Instant.now().minusSeconds(1));

        assertThat(passwordResetService.isLinkValid(TOKEN)).isFalse();
        assertThat(passwordResetService.resetPassword(TOKEN, NEW_PASSWORD, NEW_PASSWORD)).isFalse();
        verifyLinkNotSpent();
    }

    @ParameterizedTest
    @NullSource
    @EnumSource(value = ClientRole.class, names = "ADMIN")
    void linkOfAnAdminOrNoRole_isInvalid(ClientRole role) {
        linkBelongsTo(role, Instant.now().plusSeconds(60));

        assertThat(passwordResetService.isLinkValid(TOKEN)).isFalse();
        assertThat(passwordResetService.resetPassword(TOKEN, NEW_PASSWORD, NEW_PASSWORD)).isFalse();
        verifyLinkNotSpent();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "null", value = {
            "null      | null      | La contraseña es obligatoria.",
            "weak      | weak      | al menos 8 caracteres",
            "Newpass1! | Newpass2! | Las contraseñas no coinciden.",
            "Newpass1! | null      | Las contraseñas no coinciden."
    })
    void resetPassword_badPassword_keepsTheLink(String password, String confirm, String message) {
        validLink();

        assertThatThrownBy(() -> passwordResetService.resetPassword(TOKEN, password, confirm))
                .isInstanceOf(InvalidClientDataException.class)
                .hasMessageContaining(message);
        verifyLinkNotSpent();
    }

    @Test
    void resetPassword_storesTheHashAndWarnsTheStoredEmail() throws MessagingException {
        validLink();
        consumingChanges(1);

        assertThat(passwordResetService.resetPassword(TOKEN, NEW_PASSWORD, NEW_PASSWORD)).isTrue();

        verify(clientRepository).consumeResetToken(eq(7L), eq(ResetTokens.hash(TOKEN)), hashCaptor.capture(), any());
        assertThat(hashCaptor.getValue()).isNotEqualTo(NEW_PASSWORD);
        assertThat(passwordEncoder.matches(NEW_PASSWORD, hashCaptor.getValue())).isTrue();
        verify(emailService).sendPasswordChanged(STORED_EMAIL);
    }

    @Test
    void resetPassword_linkSpentMeanwhile_isFalseAndSendsNothing() {
        validLink();
        consumingChanges(0);

        assertThat(passwordResetService.resetPassword(TOKEN, NEW_PASSWORD, NEW_PASSWORD)).isFalse();
        verifyNoInteractions(emailService);
    }

    @Test
    void resetPassword_messagingFailure_keepsTheChangeAndLogsIt(CapturedOutput output) throws MessagingException {
        assertNoticeFailureKeepsTheChange(output, new MessagingException("rejected " + TOKEN));
    }

    @Test
    void resetPassword_mailFailure_keepsTheChangeAndLogsIt(CapturedOutput output) throws MessagingException {
        assertNoticeFailureKeepsTheChange(output, new MailSendException("rejected " + TOKEN));
    }

    private void assertNoticeFailureKeepsTheChange(CapturedOutput output, Exception failure) throws MessagingException {
        validLink();
        consumingChanges(1);
        doThrow(failure).when(emailService).sendPasswordChanged(STORED_EMAIL);

        assertThat(passwordResetService.resetPassword(TOKEN, NEW_PASSWORD, NEW_PASSWORD)).isTrue();

        assertThat(output).contains("ERROR").contains("Could not send the password changed email for client 7");
        assertThat(output).doesNotContain(TOKEN).doesNotContain(NEW_PASSWORD);
    }
}
