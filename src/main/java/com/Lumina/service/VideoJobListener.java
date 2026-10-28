package com.Lumina.service;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = {"media.pipeline.enabled", "media.worker.enabled"}, havingValue = "true", matchIfMissing = true)
public class VideoJobListener {
    private final VideoJobs jobs;
    @KafkaListener(topics = "${media.kafka.topic:video.processing.requested}", groupId = "lumina-video-inbox")
    public void receive(String id) {
        // Commit the inbox transaction before acknowledging. No long FFmpeg work inside poll().
        jobs.accept(UUID.fromString(id));
    }
}
