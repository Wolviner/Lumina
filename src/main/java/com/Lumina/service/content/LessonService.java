package com.Lumina.service.content;

import com.Lumina.dto.content.LessonRequest;
import com.Lumina.dto.content.LessonResponse;
import java.util.List;
import java.util.UUID;

public interface LessonService {
    List<LessonResponse> list(UUID courseId);
    LessonResponse get(UUID courseId, UUID lessonId);
    LessonResponse create(UUID courseId, LessonRequest request);
    LessonResponse update(UUID courseId, UUID lessonId, LessonRequest request);
    void delete(UUID courseId, UUID lessonId);
}
