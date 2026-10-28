package com.Lumina.entity.content;

import com.Lumina.entity.identity.User;
import com.Lumina.entity.engagement.Review;
import jakarta.persistence.*;
import jakarta.persistence.CascadeType;
import lombok.*;
import org.hibernate.annotations.*;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Entity
@Table(name = "courses", indexes = {
        @Index(name = "idx_course_slug", columnList = "slug", unique = true),
        @Index(name = "idx_course_mentor", columnList = "mentor_id"),
        @Index(name = "idx_course_category", columnList = "category_id"),
        @Index(name = "idx_course_status", columnList = "status"),
        @Index(name = "idx_course_published", columnList = "published_at")
})
@SQLRestriction("is_deleted = false")
@SQLDelete(sql = "UPDATE courses SET is_deleted = true, version = version + 1 WHERE id = ? AND version = ?")
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class Course {

    @Id
    @UuidGenerator
    @Column(updatable = false, nullable = false)
    private UUID id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, unique = true, length = 200)
    private String slug;

    @Column(columnDefinition = "text")
    private String description;

    @Column(name = "short_description", length = 500)
    private String shortDescription;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "mentor_id", nullable = false)
    private User mentor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private CourseStatus status = CourseStatus.DRAFT;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private CourseLevel level = CourseLevel.BEGINNER;

    @Column(length = 10)
    @Builder.Default
    private String language = "en";

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(name = "compare_at_price", precision = 10, scale = 2)
    private BigDecimal compareAtPrice; // Original price shown as strikethrough

    @Column(length = 3)
    @Builder.Default
    private String currency = "USD";

    @Column(name = "thumbnail_url", length = 500)
    private String thumbnailUrl;

    @Column(name = "preview_video_url", length = 500)
    private String previewVideoUrl; // Free trailer

    @Column(name = "total_duration_seconds")
    private Integer totalDurationSeconds; // Computed cache

    @Column(name = "total_lessons")
    private Integer totalLessons; // Computed cache

    // PostgreSQL JSONB columns for flexible arrays
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "requirements", columnDefinition = "jsonb")
    @Builder.Default
    private List<String> requirements = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "objectives", columnDefinition = "jsonb")
    @Builder.Default
    private List<String> objectives = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "target_audience", columnDefinition = "jsonb")
    @Builder.Default
    private List<String> targetAudience = new ArrayList<>();

    @OneToMany(mappedBy = "course", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    @Builder.Default
    private List<Lesson> lessons = new ArrayList<>();

    @OneToMany(mappedBy = "course", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<CourseMaterial> materials = new ArrayList<>();

    @OneToMany(mappedBy = "course", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<Announcement> announcements = new ArrayList<>();

    @OneToMany(mappedBy = "course", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<Review> reviews = new ArrayList<>();

    @ManyToMany
    @JoinTable(
            name = "course_tags",
            joinColumns = @JoinColumn(name = "course_id"),
            inverseJoinColumns = @JoinColumn(name = "tag_id"),
            indexes = {
                    @Index(name = "idx_course_tag_course", columnList = "course_id"),
                    @Index(name = "idx_course_tag_tag", columnList = "tag_id")
            }
    )
    @Builder.Default
    private Set<Tag> tags = new HashSet<>();

    @Column(name = "published_at")
    private Instant publishedAt;

    @Builder.Default
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean publishWhenReady = false;

    @Column(name = "is_deleted", nullable = false)
    @Builder.Default
    private Boolean isDeleted = false;

    @Version
    @Builder.Default
    private Long version = 0L; // Optimistic locking for concurrent mentor edits

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    // Helper to check if publicly visible
    public boolean isPublished() {
        return status == CourseStatus.PUBLISHED && publishedAt != null;
    }
}

