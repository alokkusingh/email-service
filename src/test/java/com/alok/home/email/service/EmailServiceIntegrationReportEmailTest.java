package com.alok.home.email.service;

import com.alok.home.commons.audit.client.AuditEventClient;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.util.List;
import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EmailServiceIntegrationReportEmailTest {

    @Test
    void rendersEscapedHtmlTableAndPlainTextAlternative() throws Exception {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        AuditEventClient auditEventClient = mock(AuditEventClient.class);
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(message);
        EmailService emailService = new EmailService(mailSender, templateEngine(), auditEventClient);
        Map<String, Object> row = Map.of(
                "number", 1,
                "test", "API endpoint response",
                "endpointAndParameters", "/home/api/accounts?value=<script>alert(1)</script>",
                "callAndParameters", "HTTP GET; expected HTTP 200; actual HTTP 500",
                "result", "FAIL");
        Map<String, Object> model = Map.ofEntries(
                Map.entry("title", "Home Stack API integration report"),
                Map.entry("heading", "Home API integration checks"),
                Map.entry("result", "FAILED"),
                Map.entry("executionDescription", "Isolated API endpoint integration checks"),
                Map.entry("summary", "0 passed, 1 failed (0.0% overall pass rate); endpoints 0/1 passed (0.0%); minimum endpoint pass rate 90%"),
                Map.entry("elapsedMillis", 123),
                Map.entry("completedAt", "2026-12-25T13:03:00Z"),
                Map.entry("tests", List.of(row)),
                Map.entry("skippedEndpoints", List.of(Map.of(
                        "number", 1,
                        "endpoint", "GET /home/api/actuator/health/readiness",
                        "reason", "Actuator health probes are excluded"))),
                Map.entry("dataProfile", List.of()),
                Map.entry("checkStage", "HTTP endpoint checks"),
                Map.entry("causeType", "IllegalStateException"));

        emailService.sendHtmlAndTextMessage(
                "recipient@example.test", "Home API integration checks: FAILED",
                "integration-readonly-report", model, "A plain-text result row.");

        var captor = org.mockito.ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(captor.capture());
        verify(auditEventClient).record(org.mockito.ArgumentMatchers.any());
        MimeMessage sentMessage = captor.getValue();
        assertThat(sentMessage.getSubject()).isEqualTo("Home API integration checks: FAILED");
        assertThat(sentMessage.isMimeType("multipart/alternative")).isTrue();
        Multipart parts = (Multipart) sentMessage.getContent();
        assertThat(parts.getCount()).isEqualTo(2);
        assertThat(parts.getBodyPart(0).isMimeType("text/plain")).isTrue();
        assertThat(parts.getBodyPart(0).getContent()).isEqualTo("A plain-text result row.");

        String html = (String) parts.getBodyPart(1).getContent();
        org.jsoup.nodes.Document document = org.jsoup.Jsoup.parse(html);
        assertThat(document.select("table[aria-label='Executed integration checks'] tbody tr")).hasSize(1);
        assertThat(document.select("table[aria-label='Executed integration checks'] tbody tr").getFirst().text())
                .contains("API endpoint response /home/api/accounts?value=<script>alert(1)</script>",
                        "HTTP GET; expected HTTP 200; actual HTTP 500",
                        "expected HTTP 200", "actual HTTP 500", "FAIL");
        assertThat(document.select("script")).isEmpty();
        assertThat(html).contains("&lt;script&gt;alert(1)&lt;/script&gt;", "#a61b1b");
        assertThat(document.select("table[aria-label='Skipped tests and endpoints'] tbody tr")).hasSize(1);
        assertThat(document.select("table[aria-label='Skipped tests and endpoints'] tbody tr").getFirst().text())
                .contains("GET /home/api/actuator/health/readiness", "Actuator health probes are excluded");
        assertThat(document.text()).contains("Home Stack API integration report", "0 passed, 1 failed",
                "0.0% overall pass rate", "HTTP endpoint checks", "Elapsed time: 123 ms");
    }

    private SpringTemplateEngine templateEngine() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setCacheable(false);

        SpringTemplateEngine templateEngine = new SpringTemplateEngine();
        templateEngine.setTemplateResolver(resolver);
        return templateEngine;
    }
}