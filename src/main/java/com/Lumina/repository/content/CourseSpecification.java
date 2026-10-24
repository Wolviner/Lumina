// com.Lumina.repository.content.CourseSpecification.java
package com.Lumina.repository.content;

import com.Lumina.dto.course.CourseSearchRequest;
import com.Lumina.entity.content.Course;
import com.Lumina.entity.content.CourseStatus;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

public class CourseSpecification {

    public static Specification<Course> withSearch(CourseSearchRequest request) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Text search on title and description
            if (request.getQuery() != null && !request.getQuery().isBlank()) {
                String likePattern = "%" + request.getQuery().toLowerCase(java.util.Locale.ROOT) + "%";
                Predicate titlePred = cb.like(cb.lower(root.get("title")), likePattern);
                Predicate descPred = cb.like(cb.lower(root.get("description")), likePattern);
                predicates.add(cb.or(titlePred, descPred));
            }

            // Category
            if (request.getCategoryId() != null) {
                predicates.add(cb.equal(root.get("category").get("id"), request.getCategoryId()));
            }

            // Levels
            if (request.getLevels() != null && !request.getLevels().isEmpty()) {
                predicates.add(root.get("level").in(request.getLevels()));
            }

            // Status
            if (request.getStatus() != null) {
                predicates.add(cb.equal(root.get("status"), request.getStatus()));
            }

            // Price range
            if (request.getMinPrice() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("price"), request.getMinPrice()));
            }
            if (request.getMaxPrice() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("price"), request.getMaxPrice()));
            }

            // Mentor
            if (request.getMentorId() != null) {
                predicates.add(cb.equal(root.get("mentor").get("id"), request.getMentorId()));
            }

            // Language
            if (request.getLanguage() != null) {
                predicates.add(cb.equal(root.get("language"), request.getLanguage()));
            }

            // Published filter
            if (Boolean.TRUE.equals(request.getIsPublished())) {
                predicates.add(cb.equal(root.get("status"), CourseStatus.PUBLISHED));
                predicates.add(cb.isNotNull(root.get("publishedAt")));
            }
            if (Boolean.FALSE.equals(request.getIsPublished())) {
                predicates.add(cb.or(cb.notEqual(root.get("status"), CourseStatus.PUBLISHED),
                        cb.isNull(root.get("publishedAt"))));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
