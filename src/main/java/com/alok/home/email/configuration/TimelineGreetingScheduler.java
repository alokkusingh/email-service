package com.alok.home.email.configuration;

import com.alok.home.commons.dto.api.response.LifeEventResponseDTO;
import com.alok.home.email.service.EmailService;
import com.alok.home.email.service.HomeStackApiService;
import jakarta.mail.MessagingException;
import org.springframework.scheduling.annotation.Scheduled;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.stereotype.Component;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class TimelineGreetingScheduler {

    private final HomeStackApiService homeStackApiService;
    private final EmailService emailService;

    public TimelineGreetingScheduler(HomeStackApiService homeStackApiService, EmailService emailService) {
        this.homeStackApiService = homeStackApiService;
        this.emailService = emailService;
    }

    // Runs every day at 9:00 AM IST
    @Scheduled(cron = "0 0 9 * * ?", zone = "Asia/Kolkata") // Every day at 9:00 AM
    @SchedulerLock(name = "dailyTimelineEventGreetings", lockAtLeastFor = "PT4M", lockAtMostFor = "PT14M")
    void scheduleDailyTimelineEventGreetings() throws MessagingException {

        LocalDate today = LocalDate.now();
        int currentMonth = today.getMonthValue();
        int currentDay = today.getDayOfMonth();

        List<LifeEventResponseDTO> timelines = homeStackApiService.getAllTimelineData();

        for (LifeEventResponseDTO memberTimeline : timelines) {
            String recipientEmail = homeStackApiService.getEmailForMember(memberTimeline.getName());
            if (recipientEmail == null) {
                continue; // Skip if no email is configured for this family member
            }

            for (LifeEventResponseDTO.EventDTO event : memberTimeline.getEvents()) {

                // NEW FEATURE: Check if the event ended TODAY
                if (event.getEndDate() != null && event.getEndDate().equals(today)) {
                    Map<String, Object> thymeleafModel = new HashMap<>();
                    thymeleafModel.put("heading", "Milestone Completed Today!");
                    thymeleafModel.put("name", memberTimeline.getName());
                    thymeleafModel.put("eventType", event.getEventType());
                    thymeleafModel.put("startDate", event.getEventDate().toString());
                    thymeleafModel.put("endDate", event.getEndDate().toString());
                    thymeleafModel.put("duration", formatPeriodString(event.getDuration()));
                    thymeleafModel.put("notes", event.getNotes());
                    thymeleafModel.put("isClosureToday", true);

                    String subject = String.format("Milestone Completed: %s", event.getEventType());

                    emailService.sendHtmlMessage(
                            recipientEmail,
                            subject,
                            "template-thymeleaf-timeline-greeting.html",
                            thymeleafModel
                    );

                    continue; // Skip processing anniversary rules for this event
                }

                // EXISTING RULE: If endDate is set (and wasn't today), DO NOT send anniversary email
                if (event.getEndDate() != null) {
                    continue;
                }

                // EXISTING RULE: Match anniversary on the eventDate
                LocalDate eventDate = event.getEventDate();
                if (eventDate.getMonthValue() == currentMonth && eventDate.getDayOfMonth() == currentDay) {

                    int yearsSinceStart = today.getYear() - eventDate.getYear();

                    // Skip if the event was created today (0 years anniversary)
                    if (yearsSinceStart <= 0) {
                        continue;
                    }

                    Map<String, Object> thymeleafModel = new HashMap<>();
                    thymeleafModel.put("heading", "Milestone Anniversary Reminder");
                    thymeleafModel.put("name", memberTimeline.getName());
                    thymeleafModel.put("eventType", event.getEventType());
                    thymeleafModel.put("yearsSinceStart", yearsSinceStart);
                    thymeleafModel.put("startDate", event.getEventDate().toString());
                    thymeleafModel.put("currentAge", formatPeriodString(event.getEventAge()));
                    thymeleafModel.put("notes", event.getNotes());
                    thymeleafModel.put("isClosureToday", false);

                    String subject = String.format("Milestone Anniversary: %s (%d Year%s)",
                            event.getEventType(), yearsSinceStart, yearsSinceStart > 1 ? "s" : "");

                    emailService.sendHtmlMessage(
                            recipientEmail,
                            subject,
                            "template-thymeleaf-timeline-greeting.html",
                            thymeleafModel
                    );
                }
            }
        }
    }

    private String formatPeriodString(String periodStr) {
        if (periodStr == null || periodStr.isEmpty()) return "";
        return periodStr.replace("Y:", "")
                .replace("M:", " year(s), ")
                .replace("D:", " month(s), ") + " day(s)";
    }
}

