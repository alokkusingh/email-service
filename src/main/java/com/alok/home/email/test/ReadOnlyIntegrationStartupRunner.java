package com.alok.home.email.test;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.Arrays;

@Slf4j
@Component
@Profile("integration-readonly")
public class ReadOnlyIntegrationStartupRunner implements ApplicationRunner {

    private final Environment environment;
    private final DataSource dataSource;
    private final ReadOnlyTransactionEmailChecks checks;
    private final ReadOnlyIntegrationReportMailer reportMailer;
    private final String configuredUsername;
    private final String expectedJdbcUrl;
    private final boolean allowRoot;

    public ReadOnlyIntegrationStartupRunner(
            Environment environment,
            DataSource dataSource,
            ReadOnlyTransactionEmailChecks checks,
            ReadOnlyIntegrationReportMailer reportMailer,
            @Value("${spring.datasource.username}") String configuredUsername,
            @Value("${email.integration-readonly.expected-jdbc-url}") String expectedJdbcUrl,
            @Value("${email.integration-readonly.allow-root:false}") boolean allowRoot
    ) {
        this.environment = environment;
        this.dataSource = dataSource;
        this.checks = checks;
        this.reportMailer = reportMailer;
        this.configuredUsername = configuredUsername;
        this.expectedJdbcUrl = expectedJdbcUrl;
        this.allowRoot = allowRoot;
    }

    @Override
    public void run(ApplicationArguments args) {
        long startTime = System.nanoTime();
        String checkStage = "profile and database-user validation";
        ReadOnlyTransactionEmailChecks.Summary summary;
        try {
            validateProfilesAndUsername();
            checkStage = "datasource verification";
            validateConnection();
            checkStage = "repository and service checks";
            summary = checks.runChecks();
        } catch (RuntimeException exception) {
            sendFailureReport(checkStage, exception, startTime);
            if ("repository and service checks".equals(checkStage)) {
                throw failure(checkStage, exception);
            }
            throw exception;
        }
        try {
            reportMailer.sendPassed(summary, elapsedMillis(startTime));
        } catch (RuntimeException exception) {
            throw failure("test report delivery", exception);
        }
        log.info(
                "Read-only email integration checks passed: checkedRows={}, nullTimestamps={}, nullBanks={}, " +
                        "nullDescriptions={}, nullVerifiedBy={}, nullEmails={}, nullSubjects={}, zeroAmounts={}, " +
                        "negativeAmounts={}",
                summary.checkedRows(), summary.nullTimestampRows(), summary.nullBankRows(),
                summary.nullDescriptionRows(), summary.nullVerifiedByRows(), summary.nullEmailRows(),
                summary.nullSubjectRows(), summary.zeroAmountRows(), summary.negativeAmountRows()
        );
    }

    private void sendFailureReport(String checkStage, RuntimeException exception, long startTime) {
        try {
            reportMailer.sendFailed(checkStage, exception.getClass().getSimpleName(), elapsedMillis(startTime));
        } catch (RuntimeException reportException) {
            log.error("Unable to deliver failed integration test report (cause type: {})",
                    reportException.getClass().getSimpleName());
        }
    }

    private long elapsedMillis(long startTime) {
        return (System.nanoTime() - startTime) / 1_000_000;
    }

    private void validateProfilesAndUsername() {
        boolean productionProfileActive = Arrays.asList(environment.getActiveProfiles()).contains("prod");
        boolean readonlyProfileActive = Arrays.asList(environment.getActiveProfiles()).contains("integration-readonly");
        if (!productionProfileActive || !readonlyProfileActive) {
            throw new IllegalStateException("Both prod and integration-readonly profiles must be active");
        }
        if (configuredUsername == null || configuredUsername.isBlank()
                || (!allowRoot && "root".equalsIgnoreCase(configuredUsername.trim()))) {
            throw new IllegalStateException("A dedicated non-root read-only database username is required");
        }
    }

    private void validateConnection() {
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metadata = connection.getMetaData();
            String actualUser = metadata.getUserName();
            boolean matchingUser = actualUser != null
                    && (actualUser.equals(configuredUsername) || actualUser.startsWith(configuredUsername + "@"));
            if (!connection.isReadOnly()
                    || !"MySQL".equalsIgnoreCase(metadata.getDatabaseProductName())
                    || !isExpectedDatabase(metadata.getURL())
                    || !matchingUser) {
                throw new IllegalStateException("Datasource is not the expected read-only MySQL home-stack connection");
            }
        } catch (SQLException exception) {
            throw failure("datasource verification", exception);
        }
    }

    private boolean isExpectedDatabase(String jdbcUrl) {
        return jdbcUrl != null && (jdbcUrl.equals(expectedJdbcUrl) || jdbcUrl.startsWith(expectedJdbcUrl + "?"));
    }

    private IllegalStateException failure(String check, Exception exception) {
        log.error("Read-only email integration check failed during {} (cause type: {})",
                check, exception.getClass().getSimpleName());
        return new IllegalStateException("Read-only email integration check failed during " + check
                + " (cause type: " + exception.getClass().getSimpleName() + ")");
    }
}