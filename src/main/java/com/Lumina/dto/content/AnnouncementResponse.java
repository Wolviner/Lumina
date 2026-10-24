package com.Lumina.dto.content;

import java.time.Instant;
import java.util.UUID;

public record AnnouncementResponse(UUID id, UUID courseId, UUID mentorId, String title,
                                   String content, Boolean isPinned, Instant createdAt) {}
