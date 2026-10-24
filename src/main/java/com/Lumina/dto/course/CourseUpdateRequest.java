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
    @PositiveOrZero
    private Long version;

    @Size(min = 1, max = 200) @Pattern(regexp = "(?s).*\\S.*")
    private String title;

    @Size(max = 500)
    private String shortDescription;

    @Size(min = 1, max = 5000) @Pattern(regexp = "(?s).*\\S.*")
    private String description;

    private UUID categoryId;
    private CourseLevel level;

    @DecimalMin("0.00") @Digits(integer = 8, fraction = 2)
    private BigDecimal price;

    @DecimalMin("0.00") @Digits(integer = 8, fraction = 2)
    private BigDecimal compareAtPrice;

    @Pattern(regexp = "[A-Z]{3}")
    private String currency;

    @Size(max = 500)
    private String thumbnailUrl;

    @Size(max = 500)
    private String previewVideoUrl;

    @Size(max = 4)
    private String language;

    private List<String> requirements;
    private List<String> objectives;
    private List<String> targetAudience;
    private Set<@NotNull UUID> tagIds;
}
