// com.Lumina.repository.content.CourseRepository.java
package com.Lumina.repository.content;

import com.Lumina.entity.content.Course;
import com.Lumina.entity.content.CourseStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface CourseRepository extends JpaRepository<Course, UUID>, JpaSpecificationExecutor<Course> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Course c where c.id = :id")
    Optional<Course> lockById(@Param("id") UUID id);
    long countByMentorId(UUID mentorId);
    long countByMentorIdAndStatus(UUID mentorId, CourseStatus status);
    @Query("select coalesce(sum(c.totalLessons),0) from Course c where c.mentor.id = :id")
    long totalMentorLessons(@Param("id") UUID id);

    // Public listing: published + not deleted (SQLRestriction handles deleted)
    @Query("SELECT c FROM Course c WHERE c.status = :status")
    Page<Course> findByStatus(@Param("status") CourseStatus status, Pageable pageable);

    // Mentor dashboard: all courses by mentor (including drafts)
    @EntityGraph(attributePaths = {"category", "mentor"})
    Page<Course> findByMentorId(UUID mentorId, Pageable pageable);

    // Public detail with all associations
    @EntityGraph(attributePaths = {"category", "mentor", "tags"})
    Optional<Course> findWithDetailsById(UUID id);

    // For updates: fetch with version check
    @EntityGraph(attributePaths = {"mentor"})
    Optional<Course> findWithMentorById(UUID id);

    // Check slug uniqueness (for generation)
    boolean existsBySlug(String slug);

    @Query(value = "SELECT EXISTS(SELECT 1 FROM courses WHERE slug = :slug AND id <> :id)", nativeQuery = true)
    boolean isSlugTaken(@Param("slug") String slug, @Param("id") UUID id);

    @Query(value = "SELECT EXISTS(SELECT 1 FROM courses WHERE slug = :slug)", nativeQuery = true)
    boolean existsSlugIncludingDeleted(@Param("slug") String slug);

    @Query(value = "SELECT EXISTS(SELECT 1 FROM courses WHERE category_id = :id)", nativeQuery = true)
    boolean hasCategoryReferences(@Param("id") UUID id);

    @Query(value = "SELECT EXISTS(SELECT 1 FROM course_tags WHERE tag_id = :id)", nativeQuery = true)
    boolean hasTagReferences(@Param("id") UUID id);

    // Admin: find deleted courses too (bypass @SQLRestriction)
    @Query(value = "SELECT * FROM courses WHERE id = :id", nativeQuery = true)
    Optional<Course> findByIdIncludingDeleted(@Param("id") UUID id);

    // Bulk operations
    @Modifying
    @Query("UPDATE Course c SET c.status = :status WHERE c.id = :id")
    int updateStatus(@Param("id") UUID id, @Param("status") CourseStatus status);

    // Statistics for mentor dashboard
    @Query("""
        SELECT COUNT(c), COALESCE(SUM(c.totalLessons), 0)
        FROM Course c
        WHERE c.mentor.id = :mentorId
        """)
    Object[] getMentorCourseStats(@Param("mentorId") UUID mentorId);
}
