package com.alok.home.email.service;

import com.alok.home.email.dto.HomeApiIntegrationReportCheck;
import com.alok.home.email.dto.HomeApiIntegrationReportRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@Profile("!integration-readonly")
public class HomeApiIntegrationReportService {

    private static final String EXECUTION_DESCRIPTION =
            "Execution: isolated in-cluster Home API endpoint checks using the read-only home-stack MySQL datasource; this is not the JUnit suite.";

    private final EmailService emailService;

    public HomeApiIntegrationReportService(EmailService emailService) {
        this.emailService = emailService;
    }

    public boolean isValid(HomeApiIntegrationReportRequest request) {
        if (request == null || !hasText(request.to()) || request.to().length() > 320 ||
                !hasText(request.subject()) || request.subject().length() > 200 ||
                !("PASSED".equals(request.result()) || "FAILED".equals(request.result())) ||
                request.checks() == null || request.checks().isEmpty() || request.checks().size() > 100 ||
                (request.skippedEndpoints() != null && request.skippedEndpoints().size() > 100) ||
                (request.minimumPassPercentage() != null &&
                        (request.minimumPassPercentage() < 0 || request.minimumPassPercentage() > 100)) ||
                request.elapsedMillis() < 0) {
            return false;
        }
        if ("FAILED".equals(request.result()) &&
                (!hasText(request.failureStage()) || request.failureStage().length() > 200 ||
                        !hasText(request.failureType()) || request.failureType().length() > 200)) {
            return false;
        }
        return request.checks().stream().allMatch(this::isValidCheck) &&
                (request.skippedEndpoints() == null || request.skippedEndpoints().stream().allMatch(this::isValidSkippedEndpoint));
    }

    public void send(HomeApiIntegrationReportRequest request) {
        long passedChecks = request.checks().stream().filter(HomeApiIntegrationReportCheck::passed).count();
        long failedChecks = request.checks().size() - passedChecks;
        double overallPassPercentage = 100.0 * passedChecks / request.checks().size();
        List<HomeApiIntegrationReportCheck> endpointChecks = request.checks().stream()
                .filter(check -> "API endpoint response".equals(check.test()))
                .toList();
        long passedEndpointChecks = endpointChecks.stream().filter(HomeApiIntegrationReportCheck::passed).count();
        String summary = String.format(Locale.ROOT, "%d passed, %d failed (%.1f%% overall pass rate)",
                passedChecks, failedChecks, overallPassPercentage);
        if (endpointChecks.isEmpty()) {
            summary += "; no HTTP endpoint checks executed";
        } else {
            summary += String.format(Locale.ROOT, "; endpoints %d/%d passed (%.1f%%)",
                    passedEndpointChecks, endpointChecks.size(),
                    100.0 * passedEndpointChecks / endpointChecks.size());
        }
        if (request.minimumPassPercentage() != null) {
            summary += "; minimum endpoint pass rate " + request.minimumPassPercentage() + "%";
        }
        Instant completedAt = Instant.now();
        List<Map<String, Object>> tests = new ArrayList<>();
        for (int index = 0; index < request.checks().size(); index++) {
            HomeApiIntegrationReportCheck check = request.checks().get(index);
            Map<String, Object> row = new HashMap<>();
            row.put("number", index + 1);
            row.put("test", check.test());
            row.put("endpointAndParameters", check.endpointAndParameters());
            row.put("callAndParameters", "HTTP " + check.method() + "; expected " + check.expected() +
                    "; actual " + check.actual());
            row.put("result", check.passed() ? "PASS" : "FAIL");
            tests.add(row);
        }
        List<Map<String, Object>> skippedEndpoints = new ArrayList<>();
        if (request.skippedEndpoints() != null) {
            for (int index = 0; index < request.skippedEndpoints().size(); index++) {
                HomeApiIntegrationReportRequest.SkippedEndpoint endpoint = request.skippedEndpoints().get(index);
                Map<String, Object> row = new HashMap<>();
                row.put("number", index + 1);
                row.put("endpoint", endpoint.endpoint());
                row.put("reason", endpoint.reason());
                skippedEndpoints.add(row);
            }
        }

        Map<String, Object> model = new HashMap<>();
        model.put("heading", "Home API integration checks");
        model.put("title", "Home Stack API integration report");
        model.put("result", request.result());
        model.put("executionDescription", EXECUTION_DESCRIPTION);
        model.put("summary", summary);
        model.put("elapsedMillis", request.elapsedMillis());
        model.put("completedAt", completedAt.toString());
        model.put("tests", tests);
        model.put("skippedEndpoints", skippedEndpoints);
        model.put("dataProfile", List.of());
        model.put("checkStage", request.failureStage());
        model.put("causeType", request.failureType());

        emailService.sendHtmlAndTextMessage(request.to(), request.subject(), "integration-readonly-report", model,
                plainTextReport(request, summary, completedAt));
    }

    private boolean isValidCheck(HomeApiIntegrationReportCheck check) {
        return check != null && hasText(check.test()) && check.test().length() <= 200 &&
                hasText(check.method()) && check.method().length() <= 16 &&
                hasText(check.endpointAndParameters()) && check.endpointAndParameters().length() <= 2048 &&
                hasText(check.expected()) && check.expected().length() <= 200 &&
                hasText(check.actual()) && check.actual().length() <= 200;
    }

    private boolean isValidSkippedEndpoint(HomeApiIntegrationReportRequest.SkippedEndpoint endpoint) {
        return endpoint != null && hasText(endpoint.endpoint()) && endpoint.endpoint().length() <= 2048 &&
                hasText(endpoint.reason()) && endpoint.reason().length() <= 500;
    }

    private String plainTextReport(
            HomeApiIntegrationReportRequest request, String summary, Instant completedAt
    ) {
        StringBuilder report = new StringBuilder("Home API integration checks: ")
                .append(request.result()).append("\n\n")
                .append(EXECUTION_DESCRIPTION).append('\n')
                .append("Summary: ").append(summary).append("\n\n")
                .append("Executed tests:\n");

        for (int index = 0; index < request.checks().size(); index++) {
            HomeApiIntegrationReportCheck check = request.checks().get(index);
            report.append(index + 1).append(". ").append(check.test())
                    .append(" | HTTP ").append(check.method())
                    .append(" | ").append(check.endpointAndParameters())
                    .append(" | expected: ").append(check.expected())
                    .append(" | actual: ").append(check.actual())
                    .append(" | ").append(check.passed() ? "PASS" : "FAIL").append('\n');
        }

        if (request.skippedEndpoints() != null && !request.skippedEndpoints().isEmpty()) {
            report.append("\nSkipped tests:\n");
            for (int index = 0; index < request.skippedEndpoints().size(); index++) {
                HomeApiIntegrationReportRequest.SkippedEndpoint endpoint = request.skippedEndpoints().get(index);
                report.append(index + 1).append(". ").append(endpoint.endpoint())
                        .append(" | reason: ").append(endpoint.reason()).append('\n');
            }
        }

        if ("FAILED".equals(request.result())) {
            report.append("\nFailure stage: ").append(request.failureStage())
                    .append("\nFailure type: ").append(request.failureType())
                    .append("\nResponse bodies and sensitive exception details are omitted.\n");
        }
        return report.append("\nElapsed time: ").append(request.elapsedMillis()).append(" ms\n")
                .append("Completed at (UTC): ").append(completedAt).append('\n')
                .append("Response bodies, database records, and credentials are not included.\n")
                .toString();
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}