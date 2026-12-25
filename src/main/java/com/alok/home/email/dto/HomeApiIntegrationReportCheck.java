package com.alok.home.email.dto;

public record HomeApiIntegrationReportCheck(
        String test,
        String method,
        String endpointAndParameters,
        String expected,
        String actual,
        boolean passed
) {
}