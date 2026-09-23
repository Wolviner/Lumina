package com.Lumina.entity.content;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "course_materials", indexes = {
        @Index(name = "idx_material_course", columnList = "course_id"),
        @Index(name = "idx_material_lesson", columnList = "lesson_id")
})
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class CourseMaterial {

    @Id
    @UuidGenerator
    @Column(updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lesson_id")
    private Lesson lesson; // Optional: attach to specific lesson or course-wide

    @Column(nullable = false, length = 200)
    private String title;

    @Column(columnDefinition = "text")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "file_type", nullable = false, length = 20)
    private MaterialFileType fileType;

    @Column(name = "storage_provider", nullable = false, length = 20)
    @Builder.Default
    private String storageProvider = "MINIO";

    @Column(name = "bucket_name", nullable = false, length = 100)
    private String bucketName;

    @Column(name = "object_key", nullable = false, length = 500)
    private String objectKey;

    @Column(name = "file_size_bytes")
    private Long fileSizeBytes;

    @Column(name = "is_downloadable", nullable = false)
    @Builder.Default
    private Boolean isDownloadable = true; // false = view-only (like secure PDF viewer)

    @Enumerated(EnumType.STRING)
    @Column(name = "access_type", nullable = false, length = 20)
    @Builder.Default
    private AccessType accessType = AccessType.ENROLLED; // FREE or ENROLLED

    @Column(name = "download_count")
    @Builder.Default
    private Integer downloadCount = 0;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}

enum MaterialFileType { PDF, ZIP, CODE, AUDIO, DOCUMENT, OTHER }
enum AccessType { FREE, ENROLLED }
