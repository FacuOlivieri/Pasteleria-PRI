package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.dto.ContactFormDTO;
import com.pasteleriaPri.Pasteleria.dto.EmailDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderDTO;
import com.pasteleriaPri.Pasteleria.helpers.OrderStateLabels;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

@Service
public class EmailService implements IEmailService {

    @Autowired
    private JavaMailSender mailSender;

    @Autowired
    private TemplateEngine templateEngine;

    /** The shop's own inbox — same account the JavaMailSender authenticates with. */
    @Value("${email.username}")
    private String shopInbox;

    @Override
    public void sendEmail(EmailDTO emailDTO) throws MessagingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

        helper.setTo(emailDTO.getAddressee());
        helper.setSubject(emailDTO.getSubject());
        helper.setText(emailDTO.getMessage(), false);

        mailSender.send(message);
    }

    /**
     * A contact form is not mail *to* the visitor, it is mail *about* the visitor:
     * it goes to the shop inbox, with the visitor's own address as Reply-To so a
     * plain "reply" in Gmail answers the right person.
     */
    @Override
    public void sendContactMessage(ContactFormDTO contactFormDTO) throws MessagingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

        helper.setTo(shopInbox);
        helper.setReplyTo(contactFormDTO.getSenderEmailDTO());
        helper.setSubject("[Web] " + contactFormDTO.getSubjectDTO());
        helper.setText(buildContactBody(contactFormDTO), false);

        mailSender.send(message);
    }

    @Override
    public void sendOrderConfirmationToShop(OrderDTO order) throws MessagingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

        helper.setTo(shopInbox);
        helper.setSubject("Nuevo pedido #" + order.getIdOrderDTO());
        helper.setText(renderOrderEmail("email/order-confirmation-shop", order), true);

        mailSender.send(message);
    }

    @Override
    public void sendOrderConfirmationToClient(OrderDTO order) throws MessagingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

        // recipientEmailDTO, not the account email: a signed-in buyer can send a
        // gift order to somebody else's inbox, and a guest has no account email
        // at all.
        helper.setTo(order.getRecipientEmailDTO());
        helper.setSubject("Confirmamos tu pedido #" + order.getIdOrderDTO());
        helper.setText(renderOrderEmail("email/order-confirmation-client", order), true);

        mailSender.send(message);
    }

    @Override
    public void sendOrderStatusUpdate(OrderDTO order) throws MessagingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

        helper.setTo(order.getRecipientEmailDTO());
        helper.setSubject("Tu pedido #" + order.getIdOrderDTO() + " - " + OrderStateLabels.label(order.getOrderStateDTO()));
        helper.setText(renderOrderEmail("email/order-status-update", order), true);

        mailSender.send(message);
    }

    @Override
    public void sendPasswordReset(String to, String resetUrl) throws MessagingException {
        Context context = new Context();
        context.setVariable("resetUrl", resetUrl);
        sendHtml(to, "Cambiá tu contraseña", templateEngine.process("email/password-reset", context));
    }

    @Override
    public void sendPasswordChanged(String to) throws MessagingException {
        sendHtml(to, "Tu contraseña cambió", templateEngine.process("email/password-changed", new Context()));
    }

    private void sendHtml(String to, String subject, String html) throws MessagingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

        helper.setTo(to);
        helper.setSubject(subject);
        helper.setText(html, true);

        mailSender.send(message);
    }

    private String renderOrderEmail(String templateName, OrderDTO order) {
        Context context = new Context();
        context.setVariable("order", order);
        context.setVariable("estadoLabel", OrderStateLabels.label(order.getOrderStateDTO()));
        context.setVariable("estadoBlurb", OrderStateLabels.blurb(order.getOrderStateDTO()));
        return templateEngine.process(templateName, context);
    }

    private String buildContactBody(ContactFormDTO contactFormDTO) {
        return """
                New message from the website contact form.

                Name:  %s
                Email: %s

                %s
                """.formatted(
                contactFormDTO.getSenderNameDTO(),
                contactFormDTO.getSenderEmailDTO(),
                contactFormDTO.getMessageDTO());
    }
}