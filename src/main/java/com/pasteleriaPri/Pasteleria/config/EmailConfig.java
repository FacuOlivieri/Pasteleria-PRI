package com.pasteleriaPri.Pasteleria.config;


import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.ResourceLoader;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.util.Properties;

@Configuration
@PropertySource("classpath:email.properties")
public class EmailConfig {

    @Value("${email.username}")
    private String email;


    @Value("${email.password}")
    private String password;


    private Properties getMailProperties() {
        Properties properties = new Properties();
        /* 1) */properties.put("mail.smtp.auth", "true");
        /* 2) */properties.put("mail.smtp.starttls.enable", "true");
        /* 3) */properties.put("mail.smtp.host", "smtp.gmail.com");
        /* 4) */properties.put("mail.smtp.port", "587");
        /* 5) */properties.put("mail.smtp.ssl.trust", "smtp.gmail.com");
        // Milliseconds. JavaMail waits forever by default, hanging whoever is sending.
        properties.put("mail.smtp.connectiontimeout", "5000");
        properties.put("mail.smtp.timeout", "10000");
        properties.put("mail.smtp.writetimeout", "10000");
        return properties;

    }

    @Bean
    public JavaMailSender getJavaMailSender() {
        JavaMailSenderImpl mailSender = new JavaMailSenderImpl();

        mailSender.setJavaMailProperties(getMailProperties());
        mailSender.setUsername(email);
        mailSender.setPassword(password);
        return mailSender;
    }

    @Bean
    public ResourceLoader resourceLoader() {
        return new DefaultResourceLoader();
    }

}
