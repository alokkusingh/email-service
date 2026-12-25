package com.alok.home.email.controller;

import com.alok.home.email.dto.HomeApiIntegrationReportRequest;
import com.alok.home.email.service.HomeApiIntegrationReportService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("!integration-readonly")
@RequestMapping("/send/integration-report")
public class HomeApiIntegrationReportController {

    private final HomeApiIntegrationReportService reportService;

    public HomeApiIntegrationReportController(HomeApiIntegrationReportService reportService) {
        this.reportService = reportService;
    }

    @PostMapping
    @Operation(summary = "Send a Home API integration report", description = "Renders structured integration checks using the email service report template.")
    public ResponseEntity<Void> sendReport(@RequestBody HomeApiIntegrationReportRequest request) {
        if (!reportService.isValid(request)) {
            return ResponseEntity.badRequest().build();
        }
        reportService.send(request);
        return ResponseEntity.status(HttpStatus.ACCEPTED).build();
    }
}