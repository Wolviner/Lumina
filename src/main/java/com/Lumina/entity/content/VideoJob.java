package com.Lumina.entity.content;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.util.UUID;

/** Durable outbox and worker inbox. Kafka carries only this job's ID. */
@Entity
@Table(name = "video_jobs", indexes = @Index(name = "idx_video_job_work", columnList = "state,available_at"))
@Getter @Setter @NoArgsConstructor
public class VideoJob {
    public enum State { PENDING, QUEUED, RUNNING, SUCCEEDED, FAILED }
    @Id private UUID id = UUID.randomUUID();
    @Column(nullable = false) private UUID videoId;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    private State state = State.PENDING;
    @Column(nullable = false) private Instant availableAt = Instant.now();
    private Instant publishedAt;
    private Instant leaseUntil;
    private UUID token;
    @Column(nullable = false) private int attempts;
    @Column(length = 500) private String error;
}
