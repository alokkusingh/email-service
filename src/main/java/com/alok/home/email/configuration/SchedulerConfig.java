package com.alok.home.email.configuration;

import com.alok.home.email.service.EmailService;
import com.alok.home.email.service.HomeStackApiService;
import jakarta.mail.MessagingException;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import javax.sql.DataSource;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

@EnableScheduling
@EnableSchedulerLock(defaultLockAtMostFor = "PT30S")
@Configuration
@Profile("!integration-readonly")
public class SchedulerConfig {

    private final EmailService emailService;
    private final HomeStackApiService homeStackApiService;

    public SchedulerConfig(EmailService emailService, HomeStackApiService homeStackApiService) {
        this.emailService = emailService;
        this.homeStackApiService = homeStackApiService;
    }

    @Bean
    public LockProvider lockProvider(DataSource dataSource) {
        return new JdbcTemplateLockProvider(dataSource);
    }

    @Scheduled(cron = "0 0 6 * * ?", zone = "Asia/Kolkata")
    @SchedulerLock(name = "dailyMorningReportLock", lockAtLeastFor = "PT4M", lockAtMostFor = "PT14M")
    void scheduleDailyMorning() throws MessagingException {
        DateTimeFormatter dateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy");

        Map<String, Object> baseModel = homeStackApiService.getDailySummaryReportData();
        baseModel.put("heading", "This is Daily Report for " + LocalDate.now().minusDays(1).format(dateTimeFormatter) + ".");
        String todayStr = LocalDate.now().toString();

        // Isolate Alok's context map completely
        Map<String, Object> alokModel = new HashMap<>(baseModel);
        alokModel.put("name", "Alok");
        emailService.sendHtmlMessage(homeStackApiService.getEmailForMember("Alok"), "Daily Report - " + todayStr, "template-thymeleaf-daily-report.html", alokModel);

        // Isolate Rachna's context map completely
        Map<String, Object> rachnaModel = new HashMap<>(baseModel);
        rachnaModel.put("name", "Rachna");
        emailService.sendHtmlMessage(homeStackApiService.getEmailForMember("Rachna"), "Daily Report - " + todayStr, "template-thymeleaf-daily-report.html", rachnaModel);
    }

    @Scheduled(cron = "0 30 12 * * ?", zone = "Asia/Kolkata")
    @SchedulerLock(name = "dailyInvestmentReportLock", lockAtLeastFor = "PT4M", lockAtMostFor = "PT14M")
    void scheduleDailyInvestmentReport() throws MessagingException {

        // 1. Fetch investment data with explicit timezone anchor
        YearMonth currentMonth = YearMonth.now(ZoneId.of("Asia/Kolkata"));
        Map<String, Object> baseModel = homeStackApiService.getInvestmentReportDataForCurrentMonthAndPreviousMonth(currentMonth);

        // Safeguard against backend API returning null instead of empty collections
        baseModel.putIfAbsent("currentMonthInvestments", Collections.emptyList());
        baseModel.putIfAbsent("previousMonthInvestments", Collections.emptyList());

        baseModel.put("heading", "Please find the month investment portfolio breakdown below.");

        String todayStr = LocalDate.now(ZoneId.of("Asia/Kolkata")).toString();

        // 2. Isolate context for Alok (Defends against mutations when adding recipients later)
        Map<String, Object> alokModel = new HashMap<>(baseModel);
        alokModel.put("name", "Alok");

        String alokEmail = homeStackApiService.getEmailForMember("Alok");
        emailService.sendHtmlMessage(alokEmail, "Investment Report - " + todayStr, "template-thymeleaf-investment-report.html", alokModel);
    }


    // Every 1st day of month at 9:05 AM
    @Scheduled(cron = "0 5 9 1 * ?", zone = "Asia/Kolkata")
    @SchedulerLock(name = "monthlyYearExpenseReport", lockAtLeastFor = "PT4M", lockAtMostFor = "PT14M")
    void scheduleMonthlyYearExpenseReport() throws MessagingException {

        int year = LocalDate.now(ZoneId.of("Asia/Kolkata")).minusDays(15).getYear();
        Map<String, Object> baseModel = homeStackApiService.getYearlyExpenseReportDataForYear(year);

        baseModel.putIfAbsent("categoryYearAndPreviousYearExpenseList", Collections.emptyList());
        baseModel.put("heading", "Yearly Expense Report for " + year + ".");
        baseModel.put("year", year);
        baseModel.put("previousYear", (year - 1));

        // Isolate Alok's context map completely
        Map<String, Object> alokModel = new HashMap<>(baseModel);
        alokModel.put("name", "Alok");
        emailService.sendHtmlMessage(homeStackApiService.getEmailForMember("Alok"), "Year Report - " + year, "template-thymeleaf-yearly-expense-report.html", alokModel);

        // Isolate Rachna's context map completely
        Map<String, Object> rachnaModel = new HashMap<>(baseModel);
        rachnaModel.put("name", "Rachna");
        emailService.sendHtmlMessage(homeStackApiService.getEmailForMember("Rachna"), "Year Report - " + year, "template-thymeleaf-yearly-expense-report.html", rachnaModel);
    }
}