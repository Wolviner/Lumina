package com.Lumina.dto.content;

import jakarta.validation.constraints.*;
import lombok.Data;

@Data
public class TagRequest {
    @NotBlank @Size(max = 50)
    private String name;
    @NotBlank @Size(max = 50) @Pattern(regexp = "[a-z0-9]+(?:-[a-z0-9]+)*")
    private String slug;
}
