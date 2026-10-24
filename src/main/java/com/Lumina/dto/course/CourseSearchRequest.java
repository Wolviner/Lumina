// com.Lumina.dto.course.CourseSearchRequest.java
package com.Lumina.dto.course;

import com.Lumina.entity.content.CourseLevel;
import com.Lumina.entity.content.CourseStatus;
import lombok.Data;
import jakarta.validation.constraints.DecimalMin;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;

@Data
public class CourseSearchRequest {
    private String query; // Search in title, description
    private UUID categoryId;
    private Set<CourseLevel> levels;
    private CourseStatus status;
    @DecimalMin("0.00")
    private BigDecimal minPrice;
    @DecimalMin("0.00")
    private BigDecimal maxPrice;
    private UUID mentorId;
    private String language;
    private Boolean isPublished; // If true, only PUBLISHED + not deleted
}
