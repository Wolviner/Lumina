package com.Lumina.dto.video;

import com.Lumina.entity.content.VideoStatus;
import java.util.UUID;

public record VideoStatusResponse(UUID id, UUID lessonId, VideoStatus status,
        Integer durationSeconds, String processingError) {}
