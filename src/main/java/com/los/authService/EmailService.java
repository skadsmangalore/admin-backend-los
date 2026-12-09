package com.los.authService;

import com.los.authException.EmailDeliveryException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class EmailService {

    private static final Logger LOGGER = LoggerFactory.getLogger(EmailService.class);
    private final JavaMailSender mailSender;
    private final String fromAddress;

    public EmailService(
            JavaMailSender mailSender,
            @Value("${spring.mail.from}") String fromAddress) {
        this.mailSender = mailSender;
        this.fromAddress = fromAddress;
    }

    public void sendOtpEmail(String email, String otp) {

        SimpleMailMessage message = new SimpleMailMessage();

        message.setFrom(fromAddress);
        message.setTo(email);
        message.setSubject("LOS Verification Code");

        message.setText(
                "Hello,\n\n"
                + "Your one-time verification code is: "
                + otp
                + "\n\n"
                + "This OTP is valid for 5 minutes.\n\n"
                + "If you did not request this code, please ignore this email.\n\n"
                + "Regards,\n"
                + "LOS Admin Team"
        );

        send(message);
    }
    public void sendManagerTemporaryPassword(
            String email,
            String managerName,
            String temporaryPassword) {

        SimpleMailMessage message = new SimpleMailMessage();

        message.setFrom(fromAddress);
        message.setTo(email);
        message.setSubject("LOS Branch Manager - Temporary Password");

        message.setText(
                "Dear " + managerName + ",\n\n"
                + "Your branch manager account has been created/updated.\n\n"
                + "Your temporary password is:\n\n"
                + temporaryPassword
                + "\n\n"
                + "Please use this temporary password to log in.\n"
                + "You should change your password after your first login.\n\n"
                + "Regards,\n"
                + "LOS Admin Team"
        );

        send(message);
    }

    public void sendCustomerPasswordSetup(
            String email,
            String customerName,
            String customerId,
            String passwordSetupLink,
            long expiryMinutes) {

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(email);
        message.setSubject("Welcome to Our Bank - Set Your Password");
        message.setText(
                "Dear " + customerName + ",\n\n"
                + "Welcome to Our Bank!\n\n"
                + "Customer ID: " + customerId + "\n\n"
                + "Please click the link below to set your password:\n"
                + passwordSetupLink + "\n\n"
                + "This link is valid for " + expiryMinutes + " minutes and can be used only once.\n\n"
                + "Regards,\n"
                + "Customer Support Team"
        );
        send(message);
    }

    private void send(SimpleMailMessage message) {
        try {
            mailSender.send(message);
        } catch (MailException exception) {
            LOGGER.error("Failed to send an email through the configured SMTP server", exception);
            throw new EmailDeliveryException(exception);
        }
    }
}
