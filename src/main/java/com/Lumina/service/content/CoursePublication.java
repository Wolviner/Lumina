package com.Lumina.service.content;

import com.Lumina.entity.content.*;
import com.Lumina.repository.content.LessonRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class CoursePublication {
    private final LessonRepository lessons;

    /** Caller holds the course write lock; finalization and curriculum edits use the same lock. */
    public boolean tryPublish(Course course) {
        if (!course.isPublishWhenReady()) return false;
        var content = lessons.findByCourseIdOrderByPositionAscIdAsc(course.getId());
        if (content.isEmpty() || content.stream().anyMatch(lesson -> lesson.getVideo() == null
                || lesson.getVideo().getStatus() != VideoStatus.READY)) return false;
        content.forEach(lesson -> lesson.setStatus(LessonStatus.PUBLISHED));
        course.setStatus(CourseStatus.PUBLISHED);
        if (course.getPublishedAt() == null) course.setPublishedAt(Instant.now());
        course.setPublishWhenReady(false);
        return true;
    }
}
