package com.Lumina.entity.learning;

import com.Lumina.entity.content.Lesson;
import com.Lumina.entity.content.Video;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;
import org.hibernate.annotations.JdbcTypeCode;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "watch_progress", indexes = {
        @Index(name = "idx_progress_enrollment_lesson", columnList = "enrollment_id, lesson_id", unique = true),
        @Index(name = "idx_progress_updated", columnList = "last_watched_at")
})
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class WatchProgress {

    @Id
    @UuidGenerator
    @Column(updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "enrollment_id", nullable = false)
    private Enrollment enrollment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lesson_id", nullable = false)
    private Lesson lesson;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "video_id")
    private Video video;

    @Column(name = "last_position_seconds", nullable = false)
    @Builder.Default
    private Integer lastPositionSeconds = 0; // Playback head (where resume)

    @Column(name = "total_watched_seconds", nullable = false)
    @Builder.Default
    private Integer totalWatchedSeconds = 0; // Cumulative actual watch time

    @Column(name = "completion_percent", nullable = false)
    @Builder.Default
    private Integer completionPercent = 0;

    @Column(name = "is_completed", nullable = false)
    @Builder.Default
    private Boolean isCompleted = false;

    @Column(name = "last_watched_at")
    @UpdateTimestamp
    private Instant lastWatchedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "device_info", columnDefinition = "jsonb")
    private Map<String, Object> deviceInfo; // {browser, os, screenSize}

    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    // Edge case: prevents marking complete if user just seeks to end
    public void updateProgress(int newPosition, int videoDuration) {
        int delta = Math.abs(newPosition - this.lastPositionSeconds);
        if (delta < 30) { // Only count if not a huge seek
            this.totalWatchedSeconds += delta;
        }
        this.lastPositionSeconds = newPosition;

        if (videoDuration > 0) {
            this.completionPercent = Math.min(100, (totalWatchedSeconds * 100) / videoDuration);
        }
        // Mark complete only if watched > 90% legitimately
        this.isCompleted = this.completionPercent >= 90;
    }
}
