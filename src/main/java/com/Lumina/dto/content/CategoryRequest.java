package com.Lumina.dto.content;

import jakarta.validation.constraints.*;
import lombok.Data;
import java.util.UUID;

@Data
public class CategoryRequest {
    @NotBlank @Size(max = 100)
    private String name;
    @NotBlank @Size(max = 100) @Pattern(regexp = "[a-z0-9]+(?:-[a-z0-9]+)*")
    private String slug;
    @Size(max = 5000)
    private String description;
    @Size(max = 50)
    private String icon;
    private UUID parentId;
    @Min(0)
    private Integer displayOrder = 0;
}
