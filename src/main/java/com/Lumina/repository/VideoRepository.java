package com.Lumina.repository;

import com.Lumina.entity.content.Video;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface VideoRepository extends JpaRepository<Video, UUID> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select v from Video v where v.id = :id")
    java.util.Optional<Video> lockById(@org.springframework.data.repository.query.Param("id") UUID id);

    @org.springframework.data.jpa.repository.Query("select v.lesson.course.id from Video v where v.id = :id")
    java.util.Optional<UUID> courseId(@org.springframework.data.repository.query.Param("id") UUID id);
    @org.springframework.data.jpa.repository.Query(value = "select * from videos where status = 'PROCESSING' and processing_job_id is null limit 1 for update skip locked", nativeQuery = true)
    java.util.Optional<Video> legacyProcessing();
}
