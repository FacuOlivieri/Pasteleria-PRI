package com.pasteleriaPri.Pasteleria.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.mail.Message;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.util.Properties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.javamail.JavaMailSender;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

@ExtendWith(MockitoExtension.class)
class EmailServiceTest {

    private static final String RECIPIENT = "ana@example.com";

    @Mock
    private JavaMailSender mailSender;

    // Real engine, so the assertions run against the actual templates.
    @Spy
    private SpringTemplateEngine templateEngine = new SpringTemplateEngine();

    @InjectMocks
    private EmailService emailService;

    @Captor
    private ArgumentCaptor<MimeMessage> messageCaptor;

    @BeforeEach
    void setUp() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setCharacterEncoding("UTF-8");
        templateEngine.setTemplateResolver(resolver);

        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
    }

    @Test
    void sendPasswordResetSendsTheLinkAndItsLifetimeToTheRecipient() throws Exception {
        String resetUrl = "http://localhost:8080/pasteleria/password/reset?token=abc-123_XYZ";

        emailService.sendPasswordReset(RECIPIENT, resetUrl);

        MimeMessage sent = sentMessage();
        assertThat(sent.getRecipients(Message.RecipientType.TO)).extracting(Object::toString)
                .containsExactly(RECIPIENT);
        assertThat(sent.getSubject()).isEqualTo("Cambiá tu contraseña");
        assertThat(body(sent))
                .contains("href=\"" + resetUrl + "\"")
                .contains("30 minutos");
    }

    @Test
    void sendPasswordChangedWarnsTheRecipientWithoutPasswordOrLink() throws Exception {
        emailService.sendPasswordChanged(RECIPIENT);

        MimeMessage sent = sentMessage();
        assertThat(sent.getRecipients(Message.RecipientType.TO)).extracting(Object::toString)
                .containsExactly(RECIPIENT);
        assertThat(sent.getSubject()).isEqualTo("Tu contraseña cambió");
        // The method never receives the password; the body must not carry a way into the account either.
        assertThat(body(sent))
                .contains("Si no fuiste vos")
                .doesNotContain("href=", "token");
    }

    private MimeMessage sentMessage() {
        verify(mailSender).send(messageCaptor.capture());
        return messageCaptor.getValue();
    }

    private static String body(Part part) throws Exception {
        Object content = part.getContent();
        return content instanceof Multipart multipart ? body(multipart.getBodyPart(0)) : (String) content;
    }
}
