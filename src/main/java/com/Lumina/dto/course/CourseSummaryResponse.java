// com.Lumina.dto.course.CourseSummaryResponse.java
package com.Lumina.dto.course;

import com.Lumina.entity.content.CourseLevel;
import com.Lumina.entity.content.CourseStatus;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Data @Builder
public class CourseSummaryResponse {
    private UUID id;
    private String title;
    private String slug;
    private String shortDescription;
    private String mentorName;
    private UUID categoryId;
    private String categoryName;
    private CourseStatus status;
    private CourseLevel level;
    private BigDecimal price;
    private BigDecimal compareAtPrice;
    private String currency;
    private String thumbnailUrl;
    private Integer totalDurationSeconds;
    private Integer totalLessons;
    private Double averageRating;
    private Integer reviewCount;
    private Instant publishedAt;
}
