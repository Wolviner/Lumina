package com.Lumina.repository;


import com.Lumina.entity.content.Lesson;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface LessonRepository extends JpaRepository<Lesson, UUID> {

    Optional<Lesson> findByVideoId(UUID videoId);
}
