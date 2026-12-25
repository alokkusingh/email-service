package com.alok.home.email.test;

import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMultipart;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
@Profile("integration-readonly")
public class ReadOnlyIntegrationReportMailer {

    private final JavaMailSender mailSender;
    private final SpringTemplateEngine templateEngine;
    private final String from;
    private final String to;

    public ReadOnlyIntegrationReportMailer(
            JavaMailSender mailSender,
            SpringTemplateEngine templateEngine,
            @Value("${spring.mail.username:}") String from,
            @Value("${email.integration-readonly.report.to:alok.ku.singh@gmail.com}") String to
    ) {
        this.mailSender = mailSender;
        this.templateEngine = templateEngine;
        this.from = from;
        this.to = to;
    }

    public void sendPassed(ReadOnlyTransactionEmailChecks.Summary summary, long elapsedMillis) {
        List<Map<String, Object>> tests = testResults(summary);
        List<Map<String, String>> skippedEndpoints = skippedEndpointResults();
        List<Map<String, String>> dataProfile = dataProfile(summary);
        send("PASSED", "Read-only email integration checks passed.", elapsedMillis, Instant.now(),
                tests, skippedEndpoints, dataProfile, null, null);
    }

    private List<Map<String, Object>> testResults(ReadOnlyTransactionEmailChecks.Summary summary) {
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(testRow(1, "Profile and database-user safety",
                "Startup profile and credentials; no HTTP endpoint or request parameters",
                "prod + integration-readonly profiles; non-root DB user unless explicitly allowed", "PASS"));
        rows.add(testRow(2, "Read-only MySQL datasource",
                "Startup datasource check; no HTTP endpoint or request parameters",
                "DataSource.getConnection(); database=home-stack; Connection.isReadOnly()=true", "PASS"));
        rows.add(testRow(3, "Read-only transaction guard",
                "Internal startup check; no HTTP endpoint or request parameters",
                "ReadOnlyTransactionEmailChecks.runChecks(); no arguments; read-only transaction required", "PASS"));

        int testNumber = 4;
        for (ReadOnlyTransactionEmailChecks.GroupResult result : summary.groupResults()) {
            String verified = Boolean.toString(result.verified());
            String repositoryCall = "TransactionEmailRepository.findTop100ByVerifiedOrderByTimestampDescIdDesc(" +
                    "verified=" + verified + ")";
            String serviceCall = "TransactionEmailService.getLatestTransactions(verified=" + verified + ")";
            String rowsFound = result.rows() + " rows";
            String endpointAndParameters = "Related API (not invoked): GET /transactions?verified=" + verified +
                    "; handler TransactionEmailController.getTransactions(verified=" + verified +
                    ") -> TransactionEmailService.getTransactions(verified=" + verified +
                    "); this check directly calls getLatestTransactions(verified=" + verified +
                    "); limit=100; order=timestamp DESC, id DESC";

            rows.add(testRow(testNumber++, result.label() + " row limit",
                    endpointAndParameters,
                    repositoryCall + " and " + serviceCall + "; limit=100", rowsFound + "; <=100: PASS"));
            rows.add(testRow(testNumber++, result.label() + " repeatability",
                    endpointAndParameters,
                    serviceCall + " called twice", "PASS; both results matched"));
            rows.add(testRow(testNumber++, result.label() + " repository/service count parity",
                    endpointAndParameters,
                    repositoryCall + " compared with " + serviceCall,
                    "PASS; repository=" + rowsFound + ", service=" + rowsFound));
            rows.add(testRow(testNumber++, result.label() + " entity-to-DTO mapping",
                    endpointAndParameters,
                    repositoryCall + " compared with " + serviceCall,
                    "PASS; verified flag and mapped fields matched for " + rowsFound));
        }

        return rows;
    }

    private Map<String, Object> testRow(
            int number, String test, String endpointAndParameters, String callAndParameters, String result
    ) {
        return Map.of("number", number, "test", test, "endpointAndParameters", endpointAndParameters,
                "callAndParameters", callAndParameters, "result", result);
    }

    private List<Map<String, String>> skippedEndpointResults() {
        return List.of(
                Map.of("number", "1", "endpoint", "GET /transactions?verified=true",
                        "reason", "Service/repository checks were selected; HTTP routing, security, and serialization are not exercised."),
                Map.of("number", "2", "endpoint", "GET /transactions?verified=false",
                        "reason", "Service/repository checks were selected; HTTP routing, security, and serialization are not exercised."),
                Map.of("number", "3", "endpoint", "PUT /transactions/{id} (id, TransactionEmailDTO body)",
                        "reason", "This endpoint updates production data, so it is excluded by the read-only policy.")
        );
    }

    private List<Map<String, String>> dataProfile(ReadOnlyTransactionEmailChecks.Summary summary) {
        return List.of(
                metric("Rows checked", summary.checkedRows()),
                metric("Rows with null timestamps", summary.nullTimestampRows()),
                metric("Rows with null banks", summary.nullBankRows()),
                metric("Rows with null descriptions", summary.nullDescriptionRows()),
                metric("Rows with null verified-by values", summary.nullVerifiedByRows()),
                metric("Rows with null email values", summary.nullEmailRows()),
                metric("Rows with null subjects", summary.nullSubjectRows()),
                metric("Rows with zero amounts", summary.zeroAmountRows()),
                metric("Rows with negative amounts", summary.negativeAmountRows())
        );
    }

    private Map<String, String> metric(String name, int value) {
        return Map.of("name", name, "value", Integer.toString(value));
    }

    public void sendFailed(String checkStage, String causeType, long elapsedMillis) {
        send("FAILED", "Read-only email integration checks failed.", elapsedMillis, Instant.now(),
                List.of(), List.of(), List.of(), checkStage, causeType);
    }

    private void send(
            String result,
            String heading,
            long elapsedMillis,
            Instant completedAt,
            List<Map<String, Object>> tests,
            List<Map<String, String>> skippedEndpoints,
            List<Map<String, String>> dataProfile,
            String checkStage,
            String causeType
    ) {
        Context context = new Context();
        context.setVariable("result", result);
        context.setVariable("heading", heading);
        context.setVariable("title", "Home Stack email integration report");
        context.setVariable("executionDescription", "Execution: production-MySQL read-only startup integration checks; this is not the JUnit suite.");
        context.setVariable("summary", null);
        context.setVariable("elapsedMillis", elapsedMillis);
        context.setVariable("completedAt", completedAt.toString());
        context.setVariable("tests", tests);
        context.setVariable("skippedEndpoints", skippedEndpoints);
        context.setVariable("dataProfile", dataProfile);
        context.setVariable("checkStage", checkStage);
        context.setVariable("causeType", causeType);

        String html = templateEngine.process("integration-readonly-report", context);
        String plainText = plainTextReport(result, heading, elapsedMillis, completedAt, tests,
                skippedEndpoints, dataProfile, checkStage, causeType);
        try {
            MimeMessage message = mailSender.createMimeMessage();
            if (from != null && !from.isBlank()) {
                message.setFrom(from);
            }
            message.setRecipients(Message.RecipientType.TO, to);
            message.setSubject("Home Stack email integration checks: " + result, StandardCharsets.UTF_8.name());

            MimeBodyPart plainPart = new MimeBodyPart();
            plainPart.setContent(plainText, "text/plain; charset=UTF-8");
            plainPart.setHeader("Content-Type", "text/plain; charset=UTF-8");
            MimeBodyPart htmlPart = new MimeBodyPart();
            htmlPart.setContent(html, "text/html; charset=UTF-8");
            htmlPart.setHeader("Content-Type", "text/html; charset=UTF-8");
            MimeMultipart alternative = new MimeMultipart("alternative");
            alternative.addBodyPart(plainPart);
            alternative.addBodyPart(htmlPart);
            message.setContent(alternative);
            message.saveChanges();

            mailSender.send(message);
        } catch (MessagingException exception) {
            throw new IllegalStateException("Unable to compose integration report email", exception);
        }
    }

    private String plainTextReport(
            String result,
            String heading,
            long elapsedMillis,
            Instant completedAt,
            List<Map<String, Object>> tests,
            List<Map<String, String>> skippedEndpoints,
            List<Map<String, String>> dataProfile,
            String checkStage,
            String causeType
    ) {
        StringBuilder report = new StringBuilder(heading)
                .append("\n\nExecution: production-MySQL read-only startup integration checks; this is not the JUnit suite.\n");
        if ("PASSED".equals(result)) {
            report.append("\nExecuted tests (one check per entry):\n");
            tests.forEach(test -> report.append("- #").append(test.get("number")).append(" ")
                    .append(test.get("test")).append(" | Endpoint and parameters: ")
                    .append(test.get("endpointAndParameters")).append(" | ").append(test.get("callAndParameters"))
                    .append(" | ").append(test.get("result")).append('\n'));
            report.append("\nHTTP endpoints not exercised:\n");
            skippedEndpoints.forEach(endpoint -> report.append("- #").append(endpoint.get("number")).append(" ")
                    .append(endpoint.get("endpoint")).append(" | ").append(endpoint.get("reason")).append('\n'));
            report.append("\nObserved data profile (counts are observations, not pass/fail assertions):\n");
            dataProfile.forEach(metric -> report.append("- ").append(metric.get("name")).append(": ")
                    .append(metric.get("value")).append('\n'));
            report.append("\nNo transaction contents or identifiers are included.\n");
        } else {
            report.append("\nFailure stage: ").append(checkStage).append('\n')
                    .append("Failure type: ").append(causeType).append('\n')
                    .append("Sensitive exception details and transaction contents are omitted.\n");
        }
        return report.append("\nElapsed time (ms): ").append(elapsedMillis)
                .append("\nCompleted at (UTC): ").append(completedAt).append('\n').toString();
    }
}