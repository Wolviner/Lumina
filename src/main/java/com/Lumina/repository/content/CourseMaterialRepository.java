package com.Lumina.repository.content;

import com.Lumina.entity.content.CourseMaterial;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface CourseMaterialRepository extends JpaRepository<CourseMaterial, UUID> {
    @org.springframework.data.jpa.repository.Query("select count(m) from CourseMaterial m join m.course c where c.mentor.id = :id and c.isDeleted = false")
    long countMentorMaterials(@org.springframework.data.repository.query.Param("id") UUID id);
    List<CourseMaterial> findByCourseIdOrderByCreatedAtDesc(UUID courseId);
    Optional<CourseMaterial> findByIdAndCourseId(UUID id, UUID courseId);
    List<CourseMaterial> findByLessonId(UUID lessonId);

    @Modifying
    @Query("update CourseMaterial m set m.downloadCount = coalesce(m.downloadCount, 0) + 1 where m.id = :id")
    int incrementDownloadCount(@Param("id") UUID id);
}
