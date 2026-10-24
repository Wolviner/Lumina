package com.Lumina.dto.content;

import com.Lumina.entity.content.*;
import java.time.Instant;
import java.util.UUID;

public record MaterialResponse(UUID id, UUID courseId, UUID lessonId, String title, String description,
        MaterialFileType fileType, Long fileSizeBytes, Boolean isDownloadable, AccessType accessType, Instant createdAt) {}
