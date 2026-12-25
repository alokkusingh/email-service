package com.alok.home.email.test;

import jakarta.mail.BodyPart;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReadOnlyIntegrationReportMailerTest {

    private final JavaMailSender mailSender = mock(JavaMailSender.class);
    private final ReadOnlyIntegrationReportMailer mailer = new ReadOnlyIntegrationReportMailer(
            mailSender, templateEngine(), "sender@example.test", "recipient@example.test"
    );

    @Test
    void sendsHtmlTablesAndPlainTextAlternativeWithoutTransactionContents() throws Exception {
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        mailer.sendPassed(new ReadOnlyTransactionEmailChecks.Summary(
                200, 1, 2, 3, 4, 5, 6, 7, 8,
                List.of(
                        new ReadOnlyTransactionEmailChecks.GroupResult("verified", true, 100),
                        new ReadOnlyTransactionEmailChecks.GroupResult("unverified", false, 100)
                )
        ), 125);

        MimeMessage message = captureMessage();
        assertThat(message.isMimeType("multipart/alternative")).isTrue();
        assertThat(message.getAllRecipients()).extracting(Object::toString)
                .containsExactly("recipient@example.test");
        assertThat(message.getFrom()).extracting(Object::toString).containsExactly("sender@example.test");
        assertThat(message.getSubject()).isEqualTo("Home Stack email integration checks: PASSED");

        EmailBody body = extractBody(message);
        assertThat(body.plainText())
                .contains("Executed tests", "Rows checked: 200", "No transaction contents or identifiers are included.")
                .doesNotContain("| # |", "private description", "private@example.test");

        org.jsoup.nodes.Document html = org.jsoup.Jsoup.parse(body.html());
        assertThat(html.select("table[aria-label='Executed integration checks'] tbody tr")).hasSize(11);
        assertThat(html.select("table[aria-label='Executed integration checks'] thead th").eachText())
                .contains("Endpoint and parameters");
        assertThat(html.select("table[aria-label='Skipped tests and endpoints'] tbody tr")).hasSize(3);
        assertThat(html.select("table[aria-label='Observed data profile'] tbody tr")).hasSize(9);
        assertThat(html.select("table[aria-label='Executed integration checks'] tbody tr").get(3).text())
                .contains("verified row limit", "GET /transactions?verified=true",
                        "TransactionEmailController.getTransactions(verified=true)",
                        "TransactionEmailService.getTransactions(verified=true)",
                        "getLatestTransactions(verified=true)", "limit=100", "order=timestamp DESC, id DESC",
                        "100 rows; <=100: PASS");
        assertThat(html.text())
                .contains("Skipped tests / endpoints", "GET /transactions?verified=true", "Rows with null timestamps")
                .doesNotContain("| # |", "private description", "private@example.test");
    }

    @Test
    void sendsEscapedFailureDetailsWithoutSensitiveExceptionDetails() throws Exception {
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        mailer.sendFailed("<script>alert('x')</script>", "SQLException", 25);

        MimeMessage message = captureMessage();
        assertThat(message.isMimeType("multipart/alternative")).isTrue();
        assertThat(message.getSubject()).isEqualTo("Home Stack email integration checks: FAILED");
        EmailBody body = extractBody(message);
        assertThat(body.plainText()).contains("<script>alert('x')</script>", "SQLException")
                .doesNotContain("password=", "database host");
        assertThat(org.jsoup.Jsoup.parse(body.html()).select("table[aria-label='Integration check failure details']"))
                .hasSize(1)
                .extracting(table -> table.text())
                .asString()
                .contains("<script>alert('x')</script>", "SQLException");
        assertThat(body.html()).doesNotContain("<script>alert('x')</script>");
    }

    private MimeMessage captureMessage() {
        var captor = org.mockito.ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(captor.capture());
        return captor.getValue();
    }

    private EmailBody extractBody(Part part) throws Exception {
        List<String> plainText = new ArrayList<>();
        List<String> html = new ArrayList<>();
        collectTextParts(part, plainText, html);
        return new EmailBody(String.join("\n", plainText), String.join("\n", html));
    }

    private void collectTextParts(Part part, List<String> plainText, List<String> html) throws Exception {
        Object content = part.getContent();
        if (content instanceof Multipart multipart) {
            for (int i = 0; i < multipart.getCount(); i++) {
                BodyPart bodyPart = multipart.getBodyPart(i);
                collectTextParts(bodyPart, plainText, html);
            }
        } else if (content instanceof String text && text.contains("<html")) {
            assertThat(part.isMimeType("text/html"))
                    .as("Rendered HTML must be sent as a text/html MIME part, got %s", part.getContentType())
                    .isTrue();
            html.add(text);
        } else if (content instanceof String text && part.isMimeType("text/html")) {
            html.add(text);
        } else if (content instanceof String text && part.isMimeType("text/plain")) {
            plainText.add(text);
        }
    }

    private static SpringTemplateEngine templateEngine() {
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

    private record EmailBody(String plainText, String html) {
    }
}