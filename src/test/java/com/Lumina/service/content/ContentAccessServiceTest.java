package com.Lumina.service.content;

import com.Lumina.entity.content.*;
import com.Lumina.entity.identity.User;
import com.Lumina.entity.learning.*;
import com.Lumina.exception.*;
import com.Lumina.repository.EnrollmentRepository;
import com.Lumina.repository.content.CourseRepository;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ContentAccessServiceTest {
    @Mock CourseRepository courses;
    @Mock EnrollmentRepository enrollments;
    @InjectMocks ContentAccessService service;
    UUID owner = UUID.randomUUID();
    Course course = Course.builder().id(UUID.randomUUID()).mentor(User.builder().id(owner).build()).build();

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void anonymousCannotReadDraft() {
        assertThrows(UnauthorizedException.class, () -> service.requireVisible(course));
    }
    @Test void anonymousCanReadPublishedCourse() {
        publish();
        assertDoesNotThrow(() -> service.requireVisible(course));
    }
    @Test void ownerCanReadDraft() {
        ContentTestSupport.authenticate(owner, "MENTOR");
        assertDoesNotThrow(() -> service.requireVisible(course));
    }
    @Test void adminCanReadDraft() {
        ContentTestSupport.authenticate(UUID.randomUUID(), "ADMIN");
        assertDoesNotThrow(() -> service.requireVisible(course));
    }
    @Test void anotherMentorCannotWriteContent() {
        ContentTestSupport.authenticate(UUID.randomUUID(), "MENTOR");
        when(courses.findWithMentorById(course.getId())).thenReturn(Optional.of(course));
        assertThrows(UnauthorizedException.class, () -> service.requireOwner(course.getId()));
    }
    @Test void activeEnrollmentAllowsLearningAccess() {
        publish();
        UUID student = UUID.randomUUID();
        ContentTestSupport.authenticate(student, "STUDENT");
        when(enrollments.findByStudentIdAndCourseIdAndStatus(student, course.getId(), EnrollmentStatus.ACTIVE))
                .thenReturn(Optional.of(Enrollment.builder().build()));
        assertDoesNotThrow(() -> service.requireLearningAccess(course));
    }
    @Test void expiredEnrollmentCannotReadLearningContent() {
        publish();
        UUID student = UUID.randomUUID();
        ContentTestSupport.authenticate(student, "STUDENT");
        when(enrollments.findByStudentIdAndCourseIdAndStatus(student, course.getId(), EnrollmentStatus.ACTIVE))
                .thenReturn(Optional.of(Enrollment.builder().expiresAt(Instant.now().minusSeconds(1)).build()));
        assertThrows(UnauthorizedException.class, () -> service.requireLearningAccess(course));
    }
    @Test void anonymousCannotReadEnrolledContent() {
        publish();
        assertThrows(UnauthorizedException.class, () -> service.requireLearningAccess(course));
        verifyNoInteractions(enrollments);
    }
    private void publish() { course.setStatus(CourseStatus.PUBLISHED); course.setPublishedAt(Instant.now()); }
}
