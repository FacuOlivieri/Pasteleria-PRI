package com.pasteleriaPri.Pasteleria.config;

import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import static org.assertj.core.api.Assertions.assertThat;

class EmailConfigTest {

    // JavaMail waits forever by default, which would hang the page that is sending the email.
    @Test
    void mailSenderHasSmtpTimeouts() {
        JavaMailSenderImpl sender = (JavaMailSenderImpl) new EmailConfig().getJavaMailSender();

        assertThat(sender.getJavaMailProperties())
                .containsEntry("mail.smtp.connectiontimeout", "5000")
                .containsEntry("mail.smtp.timeout", "10000")
                .containsEntry("mail.smtp.writetimeout", "10000");
    }
}
