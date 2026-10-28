package com.Lumina.service;

import com.Lumina.repository.VideoJobRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "media.pipeline.enabled", havingValue = "true", matchIfMissing = true)
public class VideoOutbox {
    private final VideoJobRepository jobs;
    private final VideoJobs lifecycle;
    private final KafkaTemplate<String, String> kafka;
    private final TransactionTemplate transactions;
    @Value("${media.kafka.topic:video.processing.requested}") private String topic;

    @Scheduled(fixedDelayString = "${media.outbox.poll-ms:1000}")
    public void publish() {
        for (int i = 0; i < 10 && lifecycle.recoverLegacyProcessing(); i++) { /* bounded backfill */ }
        // Duplicate publication is intentional after crashes; the durable inbox deduplicates it.
        for (int i = 0; i < 10; i++) {
            Boolean sent = transactions.execute(status -> jobs.nextOutbox(Instant.now().minusSeconds(60))
                    .map(job -> {
                        try {
                            kafka.send(topic, job.getVideoId().toString(), job.getId().toString()).get(10, TimeUnit.SECONDS);
                            job.setPublishedAt(Instant.now());
                            return true;
                        } catch (InterruptedException ex) {
                            Thread.currentThread().interrupt();
                            throw new IllegalStateException("Outbox interrupted", ex);
                        } catch (Exception ex) { throw new IllegalStateException("Kafka unavailable; job remains in outbox", ex); }
                    }).orElse(false));
            if (!Boolean.TRUE.equals(sent)) break;
        }
    }
}
