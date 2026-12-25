package com.alok.home.email.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Profile("!integration-readonly")
public class StartupEmailNotificationRunner implements ApplicationRunner {

    private final EmailService emailService;
    private final HomeStackApiService homeStackApiService;

    public StartupEmailNotificationRunner(EmailService emailService, HomeStackApiService homeStackApiService) {
        this.emailService = emailService;
        this.homeStackApiService = homeStackApiService;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        String email = null;
        int count = 20;
        while (email == null && count-- > 0) {
            email = homeStackApiService.getEmailForMember("Alok");
            if (email == null) {
                log.warn("Waiting for API service to come-up");
                Thread.sleep(5000);
            }
        }
        if (email == null) {
            log.error("Failed to retrieve email for member 'Alok'");
            return;
        }
        emailService.sendSimpleMessage(
                email,
                "HOME-STACK - Email Service is up and running",
                "Hello Alok,\n\nThis is a notification to inform you that the Email Service of your HOME-STACK application is now up and running successfully.\n\nBest regards"
        );
    }
}