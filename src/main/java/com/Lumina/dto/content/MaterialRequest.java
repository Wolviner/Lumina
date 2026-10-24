package com.Lumina.dto.content;

import com.Lumina.entity.content.*;
import jakarta.validation.constraints.*;
import lombok.Data;
import java.util.UUID;

@Data
public class MaterialRequest {
    @NotBlank @Size(max = 200)
    private String title;
    @Size(max = 5000)
    private String description;
    private UUID lessonId;
    @NotNull
    private MaterialFileType fileType;
    @NotBlank @Size(max = 100)
    private String bucketName;
    @NotBlank @Size(max = 500)
    private String objectKey;
    @PositiveOrZero
    private Long fileSizeBytes;
    @NotNull
    private Boolean isDownloadable = true;
    @NotNull
    private AccessType accessType = AccessType.ENROLLED;
}
