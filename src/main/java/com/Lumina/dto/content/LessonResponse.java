package com.Lumina.dto.content;

import com.Lumina.entity.content.LessonStatus;
import java.time.Instant;
import java.util.UUID;

public record LessonResponse(UUID id, UUID courseId, String title, String description,
        Integer position, Boolean isFreePreview, LessonStatus status,
        Integer durationSeconds, UUID videoId, Instant createdAt) {}
