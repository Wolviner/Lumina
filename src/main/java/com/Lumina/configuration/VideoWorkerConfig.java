package com.Lumina.configuration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.kafka.config.TopicBuilder;
import org.apache.kafka.clients.admin.NewTopic;
import java.util.concurrent.*;

@Configuration
@EnableScheduling
public class VideoWorkerConfig {
    @Bean("videoExecutor")
    public ThreadPoolTaskExecutor videoExecutor(@Value("${media.worker.concurrency:1}") int concurrency) {
        if (concurrency < 1 || concurrency > 32) throw new IllegalArgumentException("Worker concurrency must be 1–32");
        ThreadPoolTaskExecutor pool = new ThreadPoolTaskExecutor();
        pool.setCorePoolSize(concurrency);
        pool.setMaxPoolSize(concurrency);
        pool.setQueueCapacity(0); // Backpressure: jobs wait durably in PostgreSQL.
        pool.setThreadNamePrefix("video-worker-");
        pool.setWaitForTasksToCompleteOnShutdown(false); // Interrupt FFmpeg; unfinished leases are recoverable.
        pool.setAwaitTerminationSeconds(30);
        return pool;
    }
    @Bean(destroyMethod = "shutdownNow")
    public ScheduledExecutorService videoHeartbeats() {
        return Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "video-lease-heartbeat");
            thread.setDaemon(true);
            return thread;
        });
    }
    @Bean
    @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "media.pipeline.enabled", havingValue = "true", matchIfMissing = true)
    public NewTopic videoTopic(@Value("${media.kafka.topic:video.processing.requested}") String topic,
                              @Value("${media.kafka.partitions:3}") int partitions,
                              @Value("${media.kafka.replicas:1}") int replicas) {
        return TopicBuilder.name(topic).partitions(partitions).replicas(replicas).build();
    }

    @Bean
    @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "media.pipeline.enabled", havingValue = "true", matchIfMissing = true)
    public NewTopic videoDeadLetters(@Value("${media.kafka.topic:video.processing.requested}") String topic,
                                    @Value("${media.kafka.partitions:3}") int partitions,
                                    @Value("${media.kafka.replicas:1}") int replicas) {
        return TopicBuilder.name(topic + ".DLT").partitions(partitions).replicas(replicas).build();
    }

    @Bean
    @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "media.pipeline.enabled", havingValue = "true", matchIfMissing = true)
    public org.springframework.kafka.listener.DefaultErrorHandler videoInboxErrors(
            org.springframework.kafka.core.KafkaTemplate<String,String> kafka) {
        return new org.springframework.kafka.listener.DefaultErrorHandler(
                new org.springframework.kafka.listener.DeadLetterPublishingRecoverer(kafka),
                new org.springframework.util.backoff.FixedBackOff(1000, 2));
    }
}
