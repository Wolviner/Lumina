package com.Lumina.entity.content;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "videos", indexes = {
        @Index(name = "idx_video_lesson", columnList = "lesson_id", unique = true),
        @Index(name = "idx_video_status", columnList = "status")
})
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class Video {

    @Id
    @UuidGenerator
    @Column(updatable = false, nullable = false)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lesson_id")
    private Lesson lesson;

    @Column(name = "uploaded_by")
    private UUID uploadedBy;

    @Column(name = "processing_error", length = 500)
    private String processingError;

    private String multipartUploadId;
    private Long uploadPartSize;
    @Builder.Default
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean uploadCompleted = false;
    private UUID processingJobId;

    @Column(name = "storage_provider", nullable = false, length = 20)
    @Builder.Default
    private String storageProvider = "MINIO"; // MINIO, S3, R2

    @Column(name = "bucket_name", nullable = false, length = 100)
    private String bucketName;

    @Column(name = "object_key", length = 500)
    private String objectKey; // Path in storage (never expose directly)

    @Column(name = "original_filename", length = 255)
    private String originalFilename;

    @Column(name = "content_type", length = 50)
    private String contentType;

    @Column(name = "file_size_bytes")
    private Long fileSizeBytes;

    @Column(name = "duration_seconds")
    private Integer durationSeconds;

    @Column(length = 20)
    private String resolution; // 1920x1080

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private VideoStatus status = VideoStatus.UPLOADING;

    @Column(name = "manifest_url", length = 500)
    private String manifestUrl; // HLS .m3u8 URL (signed)

    @Column(name = "encryption_key", length = 255)
    private String encryptionKey; // For HLS AES-128 encryption

    @Column(name = "thumbnail_sprite_url", length = 500)
    private String thumbnailSpriteUrl; // VTT sprite for hover previews

    @OneToMany(mappedBy = "video", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<VideoVariant> variants = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}

