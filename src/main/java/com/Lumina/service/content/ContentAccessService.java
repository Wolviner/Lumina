package com.Lumina.service.content;

import com.Lumina.entity.content.Course;
import com.Lumina.entity.learning.EnrollmentStatus;
import com.Lumina.exception.ResourceNotFoundException;
import com.Lumina.exception.UnauthorizedException;
import com.Lumina.repository.EnrollmentRepository;
import com.Lumina.repository.content.CourseRepository;
import com.Lumina.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ContentAccessService {
    private final CourseRepository courses;
    private final EnrollmentRepository enrollments;

    public Course requireCourse(UUID courseId) {
        return courses.findWithMentorById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found"));
    }

    public Course requireOwner(UUID courseId) {
        Course course = requireCourse(courseId);
        if (!course.getMentor().getId().equals(SecurityUtils.getCurrentUserId())) {
            throw new UnauthorizedException("You can only manage your own course content");
        }
        return course;
    }

    // All curriculum mutations take the course lock first, including worker finalization.
    public Course lockOwner(UUID courseId) {
        Course course = courses.lockById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found"));
        if (!course.getMentor().getId().equals(SecurityUtils.getCurrentUserId()))
            throw new UnauthorizedException("You can only manage your own course content");
        return course;
    }

    public boolean canManage(Course course) {
        return SecurityUtils.hasRole("ADMIN")
                || course.getMentor().getId().equals(SecurityUtils.getCurrentUserId());
    }

    public void requireVisible(Course course) {
        if (!course.isPublished() && !canManage(course)) {
            throw new UnauthorizedException("This course is not published yet");
        }
    }

    public void requireLearningAccess(Course course) {
        if (canLearn(course)) return;
        requireVisible(course);
        throw new UnauthorizedException("An active enrollment is required");
    }

    public boolean canLearn(Course course) {
        if (canManage(course)) return true;
        if (!course.isPublished()) return false;
        UUID userId = SecurityUtils.getCurrentUserId();
        return userId != null && enrollments
                .findByStudentIdAndCourseIdAndStatus(userId, course.getId(), EnrollmentStatus.ACTIVE)
                .filter(enrollment -> enrollment.hasActiveAccess()).isPresent();
    }
}
