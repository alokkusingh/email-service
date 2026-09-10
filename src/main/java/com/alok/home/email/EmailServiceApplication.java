package com.alok.home.email;

import com.alok.home.email.service.EmailService;
import com.alok.home.email.service.HomeStackApiService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@Slf4j
@ConfigurationPropertiesScan({
		"com.alok.home.email.properties",
		"com.alok.home.commons.security.properties"
})
@SpringBootApplication(
		scanBasePackages = {
				"com.alok.home.email",
				"com.alok.home.commons.exception",
				"com.alok.home.commons.security"
		}
)
public class EmailServiceApplication implements ApplicationRunner {

    private final EmailService emailService;
    private final HomeStackApiService homeStackApiService;

    public EmailServiceApplication(EmailService emailService, HomeStackApiService homeStackApiService) {
        this.emailService = emailService;
        this.homeStackApiService = homeStackApiService;
    }

    public static void main(String[] args) {
		SpringApplication.run(EmailServiceApplication.class, args);
	}

    @Override
    public void run(ApplicationArguments args) throws Exception {
        // API service may take time to come up
        String email = null;
        int count = 20;
        while (email == null && count-- > 0) {
            email = homeStackApiService.getEmailForMember("Alok");
            if (email == null) {
                log.warn("Waiting for API service to come-up");
                Thread.sleep(5000);
            }
        }
        if  (email == null) {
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
