package com.Lumina.dto.video;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.UUID;

@Data
@AllArgsConstructor
public class UploadUrlResponse {
    private UUID videoId;
    private String presignedUrl;
    private String objectKey;
}