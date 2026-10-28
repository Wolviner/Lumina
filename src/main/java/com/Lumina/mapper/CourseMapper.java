// com.Lumina.mapper.CourseMapper.java
package com.Lumina.mapper;

import com.Lumina.dto.course.CourseResponse;
import com.Lumina.dto.course.CourseSummaryResponse;
import com.Lumina.entity.content.Course;
import com.Lumina.entity.content.Tag;
import com.Lumina.entity.engagement.Review;
import org.springframework.stereotype.Component;

import java.util.stream.Collectors;

@Component
public class CourseMapper {

    public CourseResponse toResponse(Course course) {
        return CourseResponse.builder()
                .id(course.getId())
                .title(course.getTitle())
                .slug(course.getSlug())
                .description(course.getDescription())
                .shortDescription(course.getShortDescription())
                .categoryId(course.getCategory() != null ? course.getCategory().getId() : null)
                .categoryName(course.getCategory() != null ? course.getCategory().getName() : null)
                .mentorId(course.getMentor().getId())
                .mentorName(course.getMentor().getFullName())
                .status(course.getStatus())
                .level(course.getLevel())
                .language(course.getLanguage())
                .price(course.getPrice())
                .compareAtPrice(course.getCompareAtPrice())
                .currency(course.getCurrency())
                .thumbnailUrl(course.getThumbnailUrl())
                .previewVideoUrl(course.getPreviewVideoUrl())
                .totalDurationSeconds(course.getTotalDurationSeconds())
                .totalLessons(course.getTotalLessons())
                .requirements(course.getRequirements())
                .objectives(course.getObjectives())
                .targetAudience(course.getTargetAudience())
                .tags(course.getTags().stream().map(Tag::getName).collect(Collectors.toSet()))
                .publishedAt(course.getPublishedAt())
                .publishWhenReady(course.isPublishWhenReady())
                .createdAt(course.getCreatedAt())
                .updatedAt(course.getUpdatedAt())
                .version(course.getVersion())
                .build();
    }

    public CourseSummaryResponse toSummaryResponse(Course course) {
        // Calculate average rating from reviews if loaded
        Double avgRating = null;
        Integer reviewCount = null;
        if (course.getReviews() != null) {
            reviewCount = course.getReviews().size();
            avgRating = course.getReviews().stream()
                    .mapToInt(Review::getRating)
                    .average()
                    .orElse(0.0);
        }

        return CourseSummaryResponse.builder()
                .id(course.getId())
                .title(course.getTitle())
                .slug(course.getSlug())
                .shortDescription(course.getShortDescription())
                .mentorName(course.getMentor() != null ? course.getMentor().getFullName() : null)
                .categoryId(course.getCategory() == null ? null : course.getCategory().getId())
                .categoryName(course.getCategory() == null ? null : course.getCategory().getName())
                .status(course.getStatus())
                .level(course.getLevel())
                .price(course.getPrice())
                .compareAtPrice(course.getCompareAtPrice())
                .currency(course.getCurrency())
                .thumbnailUrl(course.getThumbnailUrl())
                .totalDurationSeconds(course.getTotalDurationSeconds())
                .totalLessons(course.getTotalLessons())
                .averageRating(avgRating)
                .reviewCount(reviewCount)
                .publishedAt(course.getPublishedAt())
                .build();
    }
}
