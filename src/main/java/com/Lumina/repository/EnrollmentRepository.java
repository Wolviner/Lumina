package com.Lumina.repository;

import com.Lumina.entity.learning.Enrollment;
import com.Lumina.entity.learning.EnrollmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface EnrollmentRepository extends JpaRepository<Enrollment, UUID> {
    Optional<Enrollment> findByStudentIdAndCourseId(UUID studentId, UUID courseId);
    @org.springframework.data.jpa.repository.Query("select e from Enrollment e join fetch e.course c where e.student.id = :id and c.status = com.Lumina.entity.content.CourseStatus.PUBLISHED and c.isDeleted = false")
    java.util.List<Enrollment> findLearningLibrary(@org.springframework.data.repository.query.Param("id") UUID id);
    Optional<Enrollment> findByStudentIdAndCourseIdAndStatus(UUID studentId, UUID courseId, EnrollmentStatus status);
}
