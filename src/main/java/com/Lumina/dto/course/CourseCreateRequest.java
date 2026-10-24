// com.Lumina.dto.course.CourseCreateRequest.java
package com.Lumina.dto.course;

import com.Lumina.entity.content.CourseLevel;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Data
public class CourseCreateRequest {
    @NotBlank @Size(max = 200)
    private String title;

    @Size(max = 500)
    private String shortDescription;

    @NotBlank @Size(max = 5000)
    private String description;

    private UUID categoryId;

    @NotNull
    private CourseLevel level;

    @NotNull @DecimalMin("0.00") @Digits(integer = 8, fraction = 2)
    private BigDecimal price;

    @DecimalMin("0.00") @Digits(integer = 8, fraction = 2)
    private BigDecimal compareAtPrice;

    @NotBlank @Pattern(regexp = "[A-Z]{3}")
    private String currency = "USD";

    @Size(max = 500)
    private String thumbnailUrl;

    @Size(max = 500)
    private String previewVideoUrl;

    @Size(max = 4)
    private String language;

    private List<String> requirements = new ArrayList<>();
    private List<String> objectives = new ArrayList<>();
    private List<String> targetAudience = new ArrayList<>();
    private Set<@NotNull UUID> tagIds;
}
