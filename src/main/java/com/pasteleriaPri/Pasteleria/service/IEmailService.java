package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.dto.ContactFormDTO;
import com.pasteleriaPri.Pasteleria.dto.EmailDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderDTO;
import jakarta.mail.MessagingException;

public interface IEmailService {
    void sendEmail(EmailDTO emailDTO) throws MessagingException;

    /** Delivers a home-page contact form submission to the shop inbox. */
    void sendContactMessage(ContactFormDTO contactFormDTO) throws MessagingException;

    /** Tells the pastry shop a new order came in, with everything needed to prep it. */
    void sendOrderConfirmationToShop(OrderDTO order) throws MessagingException;

    /** Confirms the order to whoever is meant to receive it - order.recipientEmailDTO, not necessarily the account email. */
    void sendOrderConfirmationToClient(OrderDTO order) throws MessagingException;

    /** Tells the recipient the order's state changed, with what that state means. */
    void sendOrderStatusUpdate(OrderDTO order) throws MessagingException;

    /** Sends the password reset link. "to" must be the address stored in the account, never the typed one. */
    void sendPasswordReset(String to, String resetUrl) throws MessagingException;

    /** Warns the account owner that the password changed. */
    void sendPasswordChanged(String to) throws MessagingException;
}