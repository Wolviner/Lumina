// com.Lumina.dto.course.CourseResponse.java
package com.Lumina.dto.course;

import com.Lumina.entity.content.CourseLevel;
import com.Lumina.entity.content.CourseStatus;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Data @Builder
public class CourseResponse {
    private UUID id;
    private String title;
    private String slug;
    private String description;
    private String shortDescription;
    private UUID categoryId;
    private String categoryName;
    private UUID mentorId;
    private String mentorName;
    private CourseStatus status;
    private CourseLevel level;
    private String language;
    private BigDecimal price;
    private BigDecimal compareAtPrice;
    private String currency;
    private String thumbnailUrl;
    private String previewVideoUrl;
    private Integer totalDurationSeconds;
    private Integer totalLessons;
    private List<String> requirements;
    private List<String> objectives;
    private List<String> targetAudience;
    private Set<String> tags;
    private Instant publishedAt;
    private boolean publishWhenReady;
    private Instant createdAt;
    private Instant updatedAt;
    private Long version; // For optimistic locking in frontend
}
