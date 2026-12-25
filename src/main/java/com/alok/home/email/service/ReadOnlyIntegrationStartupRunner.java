package com.alok.home.email.service;

import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

import javax.sql.DataSource;

@Profile("integration-readonly")
public class ReadOnlyIntegrationStartupRunner extends com.alok.home.email.test.ReadOnlyIntegrationStartupRunner
        implements ApplicationRunner {

    public ReadOnlyIntegrationStartupRunner(
            Environment environment,
            DataSource dataSource,
            ReadOnlyTransactionEmailChecks checks,
            com.alok.home.email.test.ReadOnlyIntegrationReportMailer reportMailer,
            String configuredUsername,
            String expectedJdbcUrl
    ) {
        super(environment, dataSource, checks, reportMailer, configuredUsername, expectedJdbcUrl, false);
    }
}