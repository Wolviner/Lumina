package com.Lumina.dto.video;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class InitUploadRequest {
    @NotBlank
    private String fileName;
    @NotBlank private String contentType;
    @Min(1) private long fileSize;
    private java.util.UUID lessonId;
}
