// com.Lumina.service.content.CourseService.java
package com.Lumina.service.content;

import com.Lumina.dto.common.PagedResponse;
import com.Lumina.dto.course.*;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface CourseService {
    CourseResponse createCourse(CourseCreateRequest request, UUID mentorId);
    CourseResponse updateCourse(UUID courseId, CourseUpdateRequest request, UUID mentorId);
    void deleteCourse(UUID courseId, UUID mentorId);

    CourseResponse getCourseById(UUID courseId, UUID currentUserId);
    CourseResponse getCourseBySlug(String slug, UUID currentUserId);

    PagedResponse<CourseSummaryResponse> searchCourses(CourseSearchRequest request, Pageable pageable);
    PagedResponse<CourseSummaryResponse> getMentorCourses(UUID mentorId, Pageable pageable);

    CourseResponse publishCourse(UUID courseId, UUID mentorId);
    CourseResponse cancelPublication(UUID courseId, UUID mentorId);
    CourseResponse archiveCourse(UUID courseId, UUID mentorId);

    boolean isOwner(UUID courseId, UUID userId);
}
