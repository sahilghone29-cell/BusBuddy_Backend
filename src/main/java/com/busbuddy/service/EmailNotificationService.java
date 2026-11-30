package com.busbuddy.service;

import com.busbuddy.entity.Booking;
import com.busbuddy.entity.Notification;
import com.busbuddy.entity.User;
import com.busbuddy.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class EmailNotificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailNotificationService.class);

    private final NotificationRepository notificationRepository;
    private final JavaMailSender mailSender;

    @Value("${spring.mail.host:}")
    private String smtpHost;

    @Value("${app.mail.from:noreply@busbuddy.app}")
    private String fromAddress;

    public EmailNotificationService(
            NotificationRepository notificationRepository,
            @Autowired(required = false) JavaMailSender mailSender
    ) {
        this.notificationRepository = notificationRepository;
        this.mailSender = mailSender;
    }

    public boolean isSmtpConfigured() {
        return mailSender != null && smtpHost != null && !smtpHost.isBlank();
    }

    public boolean sendAndRecord(User user, Booking booking, String subject, String body) {
        boolean sent = false;
        if (isSmtpConfigured() && user != null && user.getEmail() != null) {
            try {
                SimpleMailMessage msg = new SimpleMailMessage();
                msg.setFrom(fromAddress);
                msg.setTo(user.getEmail());
                msg.setSubject(subject);
                msg.setText(body);
                mailSender.send(msg);
                sent = true;
            } catch (Exception ex) {
                log.warn("SMTP email delivery failed for user {}: {}", user.getEmail(), ex.getMessage());
            }
        }

        if (user != null) {
            Notification n = new Notification();
            n.setUser(user);
            n.setBooking(booking);
            n.setChannel(sent ? "EMAIL" : "IN_APP");
            n.setTitle(subject.length() > 155 ? subject.substring(0, 155) : subject);
            n.setMessage(body);
            notificationRepository.save(n);
        }
        return sent;
    }

    public boolean sendOtpEmail(User user, String otp, String purpose) {
        String subject = "BusBuddy Verification Code — " + purpose;
        String body = "Hello " + user.getFullName() + ",\n\n"
                + "Your one-time verification code for " + purpose + " is: " + otp + "\n"
                + "This code expires in 15 minutes. Never share it with anyone.\n\n"
                + "Safe travels,\nBusBuddy Team";
        boolean sent = false;
        if (isSmtpConfigured()) {
            try {
                SimpleMailMessage msg = new SimpleMailMessage();
                msg.setFrom(fromAddress);
                msg.setTo(user.getEmail());
                msg.setSubject(subject);
                msg.setText(body);
                mailSender.send(msg);
                sent = true;
            } catch (Exception ex) {
                log.warn("SMTP OTP delivery failed for {}: {}", user.getEmail(), ex.getMessage());
            }
        }
        // Store masked notification without logging/persisting raw OTP
        Notification n = new Notification();
        n.setUser(user);
        n.setChannel(sent ? "EMAIL" : "IN_APP");
        n.setTitle(subject);
        n.setMessage(sent
                ? "A verification code was sent to " + user.getEmail() + "."
                : "SMTP credentials not configured yet (set SMTP_HOST, SMTP_USERNAME, SMTP_PASSWORD to deliver OTP emails).");
        notificationRepository.save(n);
        return sent;
    }
}
