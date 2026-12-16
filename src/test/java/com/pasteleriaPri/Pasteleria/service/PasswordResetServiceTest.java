package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.helpers.ResetTokens;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import jakarta.mail.MessagingException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.MailSendException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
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
}
