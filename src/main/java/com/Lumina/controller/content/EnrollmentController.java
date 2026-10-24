package com.Lumina.controller.content;

import com.Lumina.dto.course.CourseSummaryResponse;
import com.Lumina.entity.learning.*;
import com.Lumina.exception.*;
import com.Lumina.mapper.CourseMapper;
import com.Lumina.repository.*;
import com.Lumina.service.content.ContentAccessService;
import com.Lumina.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.*;

@RestController
@RequiredArgsConstructor
public class EnrollmentController {
    private final EnrollmentRepository enrollments;
    private final UserRepository users;
    private final ContentAccessService access;
    private final CourseMapper mapper;

    @GetMapping("/api/v1/enrollments")
    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly=true)
    public List<LearningCourse> library() {
        return enrollments.findLearningLibrary(SecurityUtils.getCurrentUserId()).stream().filter(Enrollment::hasActiveAccess)
                .map(e->new LearningCourse(e.getId(),mapper.toSummaryResponse(e.getCourse()),e.getOverallProgressPercent())).toList();
    }
    @PostMapping("/api/v1/courses/{courseId}/enroll")
    @PreAuthorize("isAuthenticated()")
    @Transactional
    public LearningCourse enroll(@PathVariable UUID courseId) {
        var course=access.requireCourse(courseId);
        if (!course.isPublished()) throw new UnauthorizedException("This course is not published");
        if (course.getPrice().compareTo(BigDecimal.ZERO)!=0)
            throw new UnauthorizedException("Paid courses require a completed purchase before enrollment");
        var user=users.findById(SecurityUtils.getCurrentUserId()).orElseThrow(()->new ResourceNotFoundException("User not found"));
        var enrollment=enrollments.findByStudentIdAndCourseId(user.getId(),courseId).orElseGet(()->Enrollment.builder()
                .student(user).course(course).pricePaid(BigDecimal.ZERO).currency(course.getCurrency()).build());
        enrollment.setStatus(EnrollmentStatus.ACTIVE);enrollment.setExpiresAt(null);
        enrollments.saveAndFlush(enrollment);
        return new LearningCourse(enrollment.getId(),mapper.toSummaryResponse(course),enrollment.getOverallProgressPercent());
    }
    public record LearningCourse(UUID enrollmentId,CourseSummaryResponse course,Integer progress) {}
}
