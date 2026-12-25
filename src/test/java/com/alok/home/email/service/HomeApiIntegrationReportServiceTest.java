package com.alok.home.email.service;

import com.alok.home.email.dto.HomeApiIntegrationReportCheck;
import com.alok.home.email.dto.HomeApiIntegrationReportRequest;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class HomeApiIntegrationReportServiceTest {

    @Test
    void mapsEndpointChecksToTheSharedHtmlReportTemplate() {
        EmailService emailService = mock(EmailService.class);
        HomeApiIntegrationReportService reportService = new HomeApiIntegrationReportService(emailService);
        HomeApiIntegrationReportRequest request = new HomeApiIntegrationReportRequest(
                "recipient@example.test", "Home API integration checks: FAILED", "FAILED",
                List.of(
                        new HomeApiIntegrationReportCheck(
                                "Read-only datasource safeguards", "STARTUP", "MySQL schema home-stack",
                                "Read-only connection", "Safeguards passed", true),
                        new HomeApiIntegrationReportCheck(
                                "API endpoint response", "GET", "/home/api/accounts?year=2024",
                                "HTTP 200", "HTTP 500", false),
                        new HomeApiIntegrationReportCheck(
                                "API endpoint response", "GET", "/home/api/accounts",
                                "HTTP 200", "HTTP 200", true)),
                List.of(new HomeApiIntegrationReportRequest.SkippedEndpoint(
                        "GET /home/api/actuator/health/readiness", "Actuator health probes are excluded")),
                90,
                "HTTP endpoint checks", "IllegalStateException", 321);

        assertThat(reportService.isValid(request)).isTrue();
        reportService.send(request);

        var modelCaptor = org.mockito.ArgumentCaptor.forClass(Map.class);
        var plainTextCaptor = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(emailService).sendHtmlAndTextMessage(
                eq("recipient@example.test"), eq("Home API integration checks: FAILED"),
                eq("integration-readonly-report"), modelCaptor.capture(), plainTextCaptor.capture());

        Map<?, ?> model = modelCaptor.getValue();
        assertThat(model.get("title")).isEqualTo("Home Stack API integration report");
        assertThat(model.get("result")).isEqualTo("FAILED");
        assertThat(model.get("summary")).isEqualTo(
                "2 passed, 1 failed (66.7% overall pass rate); endpoints 1/2 passed (50.0%); minimum endpoint pass rate 90%");
        List<?> tests = (List<?>) model.get("tests");
        assertThat(tests).hasSize(3);
        Map<?, ?> failedCheck = (Map<?, ?>) tests.get(1);
        assertThat(failedCheck.get("endpointAndParameters")).isEqualTo("/home/api/accounts?year=2024");
        assertThat(failedCheck.get("callAndParameters"))
                .isEqualTo("HTTP GET; expected HTTP 200; actual HTTP 500");
        assertThat(failedCheck.get("result")).isEqualTo("FAIL");
        assertThat((List<?>) model.get("skippedEndpoints")).singleElement().satisfies(row -> {
            Map<?, ?> skipped = (Map<?, ?>) row;
            assertThat(skipped.get("endpoint")).isEqualTo("GET /home/api/actuator/health/readiness");
            assertThat(skipped.get("reason")).isEqualTo("Actuator health probes are excluded");
        });
        assertThat(plainTextCaptor.getValue())
                .contains("/home/api/accounts?year=2024", "expected: HTTP 200", "actual: HTTP 500",
                        "2 passed, 1 failed (66.7% overall pass rate)", "endpoints 1/2 passed (50.0%)",
                        "Skipped tests:",
                        "GET /home/api/actuator/health/readiness | reason: Actuator health probes are excluded",
                        "Failure stage: HTTP endpoint checks", "Failure type: IllegalStateException")
                .doesNotContain("response body contents");
    }

    @Test
    void rejectsInvalidOrUnboundedReportRequests() {
        HomeApiIntegrationReportService reportService = new HomeApiIntegrationReportService(mock(EmailService.class));
        HomeApiIntegrationReportRequest empty = new HomeApiIntegrationReportRequest(
                "recipient@example.test", "subject", "PASSED", List.of(), List.of(), 90, null, null, 0);

        assertThat(reportService.isValid(null)).isFalse();
        assertThat(reportService.isValid(empty)).isFalse();
        assertThat(reportService.isValid(new HomeApiIntegrationReportRequest(
                "recipient@example.test", "subject", "FAILED",
                List.of(new HomeApiIntegrationReportCheck("test", "GET", "/", "200", "500", false)),
                List.of(), 90, null, null, 0))).isFalse();
        assertThat(reportService.isValid(new HomeApiIntegrationReportRequest(
                "recipient@example.test", "subject", "PASSED",
                java.util.Collections.nCopies(101, new HomeApiIntegrationReportCheck(
                        "test", "GET", "/", "200", "200", true)), List.of(), 90, null, null, 0))).isFalse();
        assertThat(reportService.isValid(new HomeApiIntegrationReportRequest(
                "recipient@example.test", "subject", "PASSED",
                List.of(new HomeApiIntegrationReportCheck("test", "GET", "/", "200", "200", true)),
                List.of(), 101, null, null, 0))).isFalse();
    }
}