package com.Lumina.dto.content;

import jakarta.validation.constraints.*;
import lombok.Data;

@Data
public class AnnouncementRequest {
    @NotBlank @Size(max = 200)
    private String title;
    @NotBlank @Size(max = 10000)
    private String content;
    @NotNull
    private Boolean isPinned = false;
}
