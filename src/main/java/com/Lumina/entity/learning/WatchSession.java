package com.Lumina.entity.learning;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "watch_sessions", indexes = {
        @Index(name = "idx_session_active", columnList = "user_id, is_active"),
        @Index(name = "idx_session_heartbeat", columnList = "last_heartbeat_at")
})
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class WatchSession {

    @Id
    @UuidGenerator
    @Column(updatable = false, nullable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId; // Denormalized for quick cleanup queries

    @Column(name = "lesson_id", nullable = false)
    private UUID lessonId;

    @Column(name = "video_id", nullable = false)
    private UUID videoId;

    @Column(name = "started_at", nullable = false)
    @CreationTimestamp
    private Instant startedAt;

    @Column(name = "last_heartbeat_at")
    private Instant lastHeartbeatAt;

    @Column(name = "current_position_seconds")
    private Integer currentPositionSeconds;

    @Column(name = "session_token", nullable = false, unique = true, length = 255)
    private String sessionToken; // WebSocket session ID

    @Column(name = "device_info", length = 500)
    private String deviceInfo;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    // Helper: session is stale if no heartbeat in 2 minutes
    public boolean isStale() {
        return lastHeartbeatAt == null ||
                Instant.now().minusSeconds(120).isAfter(lastHeartbeatAt);
    }
}