// com.Lumina.dto.course.CourseUpdateRequest.java
package com.Lumina.dto.course;

import com.Lumina.entity.content.CourseLevel;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Data
public class CourseUpdateRequest {
    @Size(max = 200)
    private String title;

    @Size(max = 500)
    private String shortDescription;

    @Size(max = 5000)
    private String description;

    private UUID categoryId;
    private CourseLevel level;

    @DecimalMin("0.00") @Digits(integer = 8, fraction = 2)
    private BigDecimal price;

    @DecimalMin("0.00") @Digits(integer = 8, fraction = 2)
    private BigDecimal compareAtPrice;

    @Size(max = 3)
    private String currency;

    @Size(max = 500)
    private String thumbnailUrl;

    @Size(max = 500)
    private String previewVideoUrl;

    private List<String> requirements;
    private List<String> objectives;
    private List<String> targetAudience;
    private Set<UUID> tagIds;
}