package com.alok.home.email.dto;

import java.util.List;

public record HomeApiIntegrationReportRequest(
        String to,
        String subject,
        String result,
        List<HomeApiIntegrationReportCheck> checks,
        List<SkippedEndpoint> skippedEndpoints,
        Integer minimumPassPercentage,
        String failureStage,
        String failureType,
        long elapsedMillis
) {
    public record SkippedEndpoint(String endpoint, String reason) {
    }
}