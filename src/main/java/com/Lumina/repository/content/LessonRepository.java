package com.Lumina.repository.content;

import com.Lumina.entity.content.Lesson;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LessonRepository extends JpaRepository<Lesson, UUID> {
    List<Lesson> findByCourseIdOrderByPositionAscIdAsc(UUID courseId);
    Optional<Lesson> findByIdAndCourseId(UUID id, UUID courseId);
    Optional<Lesson> findByVideoId(UUID videoId);
}
