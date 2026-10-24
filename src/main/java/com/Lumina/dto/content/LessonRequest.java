package com.Lumina.dto.content;

import com.Lumina.entity.content.LessonStatus;
import jakarta.validation.constraints.*;
import lombok.Data;
import java.util.UUID;

@Data
public class LessonRequest {
    @NotBlank @Size(max = 200)
    private String title;
    @Size(max = 5000)
    private String description;
    @NotNull @Min(0)
    private Integer position = 0;
    @NotNull
    private Boolean isFreePreview = false;
    @NotNull
    private LessonStatus status = LessonStatus.DRAFT;
    private UUID videoId;
}
