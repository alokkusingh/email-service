package com.alok.home.email.service;

import com.alok.home.email.configuration.DBFailedMailIntegrationConfig;
import com.alok.home.email.configuration.MailIntegrationConfig;
import com.alok.home.email.configuration.SchedulerConfig;
import com.alok.home.email.configuration.TimelineGreetingScheduler;
import com.alok.home.email.configuration.SecurityConfig;
import com.alok.home.email.controller.impl.EmailControllerImpl;
import com.alok.home.email.test.ReadOnlyIntegrationReportMailer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.Environment;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReadOnlyIntegrationStartupRunnerTest {

    private final Environment environment = mock(Environment.class);
    private final DataSource dataSource = mock(DataSource.class);
    private final ReadOnlyTransactionEmailChecks checks = mock(ReadOnlyTransactionEmailChecks.class);
    private final ReadOnlyIntegrationReportMailer reportMailer = mock(ReadOnlyIntegrationReportMailer.class);
    private final Connection connection = mock(Connection.class);
    private final DatabaseMetaData metadata = mock(DatabaseMetaData.class);

    @BeforeEach
    void setUp() throws Exception {
        when(environment.getActiveProfiles()).thenReturn(new String[]{"prod", "integration-readonly"});
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getMetaData()).thenReturn(metadata);
        when(connection.isReadOnly()).thenReturn(true);
        when(metadata.getDatabaseProductName()).thenReturn("MySQL");
        when(metadata.getURL()).thenReturn("jdbc:mysql://mysql:3306/home-stack");
        when(metadata.getUserName()).thenReturn("integration_ro@%");
        when(checks.runChecks()).thenReturn(new ReadOnlyTransactionEmailChecks.Summary(0, 0, 0, 0, 0, 0, 0, 0, 0));
    }

    @Test
    void runsChecksWithExpectedProductionReadOnlyDatasource() throws Exception {
        runner("integration_ro").run(new DefaultApplicationArguments());

        verify(checks).runChecks();
        verify(reportMailer).sendPassed(
                eq(new ReadOnlyTransactionEmailChecks.Summary(0, 0, 0, 0, 0, 0, 0, 0, 0)), anyLong());
        verify(connection).close();
    }

    @Test
    void refusesToRunWithoutProductionProfileBeforeConnecting() throws Exception {
        when(environment.getActiveProfiles()).thenReturn(new String[]{"integration-readonly"});

        assertThatThrownBy(() -> runner("integration_ro").run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Both prod and integration-readonly profiles");

        verify(dataSource, never()).getConnection();
        verify(checks, never()).runChecks();
        verify(reportMailer).sendFailed(
                eq("profile and database-user validation"), eq("IllegalStateException"), anyLong()
        );
    }

    @Test
    void refusesRootDatabaseUserBeforeConnecting() throws Exception {
        assertThatThrownBy(() -> runner("root").run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("non-root read-only database username");

        verify(dataSource, never()).getConnection();
        verify(checks, never()).runChecks();
    }

    @Test
    void refusesDatasourceWithoutReadOnlyFlag() throws Exception {
        when(connection.isReadOnly()).thenReturn(false);

        assertThatThrownBy(() -> runner("integration_ro").run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("expected read-only MySQL");

        verify(checks, never()).runChecks();
    }

    @Test
    void sanitizesDatasourceFailures() throws Exception {
        when(dataSource.getConnection()).thenThrow(new SQLException("password=do-not-log"));

        assertThatThrownBy(() -> runner("integration_ro").run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("datasource verification")
                .hasMessageNotContaining("password=do-not-log");
        verify(reportMailer).sendFailed(
                eq("datasource verification"), eq("IllegalStateException"), anyLong()
        );
    }

    @Test
    void integrationProfileSuppressesMailAndScheduledBeans() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().setActiveProfiles("integration-readonly");
            context.register(
                    EmailService.class,
                    StartupEmailNotificationRunner.class,
                    EmailControllerImpl.class,
                    SecurityConfig.class,
                    SchedulerConfig.class,
                    TimelineGreetingScheduler.class,
                    MailIntegrationConfig.class,
                    DBFailedMailIntegrationConfig.class
            );
            context.refresh();

            assertThat(context.getBeansOfType(EmailService.class)).isEmpty();
            assertThat(context.getBeansOfType(StartupEmailNotificationRunner.class)).isEmpty();
            assertThat(context.getBeansOfType(EmailControllerImpl.class)).isEmpty();
            assertThat(context.getBeansOfType(SecurityConfig.class)).isEmpty();
            assertThat(context.getBeansOfType(SchedulerConfig.class)).isEmpty();
            assertThat(context.getBeansOfType(TimelineGreetingScheduler.class)).isEmpty();
            assertThat(context.getBeansOfType(MailIntegrationConfig.class)).isEmpty();
            assertThat(context.getBeansOfType(DBFailedMailIntegrationConfig.class)).isEmpty();
        }
    }

    @Test
    void readonlyStartupRunnerIsNotRegisteredWithoutItsOptInProfile() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.register(ReadOnlyIntegrationStartupRunner.class);
            context.refresh();

            assertThat(context.getBeansOfType(ApplicationRunner.class)).isEmpty();
        }
    }

    private ReadOnlyIntegrationStartupRunner runner(String username) {
        return new ReadOnlyIntegrationStartupRunner(
                environment, dataSource, checks, reportMailer, username, "jdbc:mysql://mysql:3306/home-stack"
        );
    }
}