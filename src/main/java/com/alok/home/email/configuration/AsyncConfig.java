package com.alok.home.email.configuration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

@Configuration
@EnableAsync // 1. Activates Spring's asynchronous execution capability
public class AsyncConfig {

    @Bean(name = "emailTaskExecutor")
    public Executor emailTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();

        // Adjust thread limits based on your system memory constraints
        executor.setCorePoolSize(3);       // Keeps 3 processing threads warm at all times
        executor.setMaxPoolSize(10);      // Scales up to 10 threads during heavy bursting
        executor.setQueueCapacity(100);   // Holds up to 100 emails in buffer before rejecting

        executor.setThreadNamePrefix("EmailAsync-");
        executor.initialize();
        return executor;
    }
}