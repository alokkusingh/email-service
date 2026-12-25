package com.alok.home.email.service;

import com.alok.home.commons.audit.client.AuditEventClient;
import com.alok.home.commons.audit.model.AuditEventCategory;
import com.alok.home.commons.audit.model.AuditEventRequest;
import com.alok.home.commons.audit.model.AuditOutcome;
import jakarta.mail.Message;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMultipart;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

import java.nio.charset.StandardCharsets;
import java.util.Map;

@Service
@Profile("!integration-readonly")
public class EmailService {

    private final JavaMailSender emailSender;
    private final SpringTemplateEngine thymeleafTemplateEngine;
    private final AuditEventClient auditEventClient;

    public EmailService(JavaMailSender emailSender, SpringTemplateEngine thymeleafTemplateEngine,
                        AuditEventClient auditEventClient) {
        this.emailSender = emailSender;
        this.thymeleafTemplateEngine = thymeleafTemplateEngine;
        this.auditEventClient = auditEventClient;
    }

    @Async("emailTaskExecutor")
    public void sendSimpleMessage(String to, String subject, String text) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setTo(to);
            message.setSubject(subject);
            message.setText(text);
            emailSender.send(message);
            recordMailEvent(AuditOutcome.SUCCESS);
        } catch (Exception e) {
            recordMailEvent(AuditOutcome.FAILURE);
            System.err.println("Failed to send simple email to: " + to + " | Error: " + e.getMessage());
        }
    }

    @Async("emailTaskExecutor")
    public void sendHtmlMessage(String to, String subject, String template, Map<String, Object> templateModel) {
        try {
            Context context = new Context();
            context.setVariables(templateModel);
            String htmlContent = thymeleafTemplateEngine.process(template, context);

            MimeMessage message = emailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(htmlContent, true);

            emailSender.send(message);
            recordMailEvent(AuditOutcome.SUCCESS);
        } catch (Exception e) {
            recordMailEvent(AuditOutcome.FAILURE);
            System.err.println("Failed to send HTML email template [" + template + "] to: " + to + " | Error: " + e.getMessage());
        }
    }

    @Async("emailTaskExecutor")
    public void sendHtmlAndTextMessage(
            String to, String subject, String template, Map<String, Object> templateModel, String plainText
    ) {
        try {
            Context context = new Context();
            context.setVariables(templateModel);
            String htmlContent = thymeleafTemplateEngine.process(template, context);

            MimeBodyPart plainPart = new MimeBodyPart();
            plainPart.setContent(plainText, "text/plain; charset=UTF-8");
            MimeBodyPart htmlPart = new MimeBodyPart();
            htmlPart.setContent(htmlContent, "text/html; charset=UTF-8");
            MimeMultipart alternative = new MimeMultipart("alternative");
            alternative.addBodyPart(plainPart);
            alternative.addBodyPart(htmlPart);

            MimeMessage message = emailSender.createMimeMessage();
            message.setRecipients(Message.RecipientType.TO, to);
            message.setSubject(subject, StandardCharsets.UTF_8.name());
            message.setContent(alternative);
            message.saveChanges();

            emailSender.send(message);
            recordMailEvent(AuditOutcome.SUCCESS);
        } catch (Exception e) {
            recordMailEvent(AuditOutcome.FAILURE);
            System.err.println("Failed to send HTML and plain-text email to: " + to + " | Error: " + e.getMessage());
        }
    }

    private void recordMailEvent(AuditOutcome outcome) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String actor = authentication == null || !authentication.isAuthenticated() ? "system" : authentication.getName();
        auditEventClient.record(new AuditEventRequest(
                actor, AuditEventCategory.EMAIL_ACTIVITY, "email-service", "mail.send", null, null, outcome, null
        ));
    }
}