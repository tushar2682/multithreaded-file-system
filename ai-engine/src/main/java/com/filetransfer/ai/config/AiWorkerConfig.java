package com.filetransfer.ai.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

@Configuration
public class AiWorkerConfig {

    @Bean(name = "aiWorkerExecutor")
    public Executor aiWorkerExecutor(@Value("${ai.worker.threads:4}") int threads) {
        ThreadPoolTaskExecutor exec = new ThreadPoolTaskExecutor();
        exec.setCorePoolSize(threads);
        exec.setMaxPoolSize(threads);
        exec.setQueueCapacity(200);
        exec.setThreadNamePrefix("ai-worker-");
        exec.initialize();
        return exec;
    }
}

