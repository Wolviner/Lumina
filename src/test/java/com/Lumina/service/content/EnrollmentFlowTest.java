package com.Lumina.service.content;

import com.Lumina.controller.content.EnrollmentController;
import com.Lumina.entity.content.*;
import com.Lumina.entity.identity.User;
import com.Lumina.entity.learning.*;
import com.Lumina.exception.UnauthorizedException;
import com.Lumina.mapper.CourseMapper;
import com.Lumina.repository.*;
import org.junit.jupiter.api.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class EnrollmentFlowTest {
    @AfterEach void clear() { org.springframework.security.core.context.SecurityContextHolder.clearContext(); }
    @Test void paidCourseCannotBeEnrolledThroughFreeEndpoint() {
        var enrollments=mock(EnrollmentRepository.class);var users=mock(UserRepository.class);var access=mock(ContentAccessService.class);
        var course=Course.builder().id(UUID.randomUUID()).price(BigDecimal.TEN).status(CourseStatus.PUBLISHED).publishedAt(Instant.now()).build();
        when(access.requireCourse(course.getId())).thenReturn(course);
        assertThrows(UnauthorizedException.class,()->new EnrollmentController(enrollments,users,access,new CourseMapper()).enroll(course.getId()));
        verifyNoInteractions(enrollments,users);
    }
    @Test void repeatedFreeEnrollmentReusesSameRecord() {
        var enrollments=mock(EnrollmentRepository.class);var users=mock(UserRepository.class);var access=mock(ContentAccessService.class);
        var user=User.builder().id(UUID.randomUUID()).build();ContentTestSupport.authenticate(user.getId(),"STUDENT");
        var course=Course.builder().id(UUID.randomUUID()).mentor(user).title("Free course").price(BigDecimal.ZERO).status(CourseStatus.PUBLISHED).publishedAt(Instant.now()).build();
        var enrollment=Enrollment.builder().id(UUID.randomUUID()).course(course).student(user).build();
        when(access.requireCourse(course.getId())).thenReturn(course);when(users.findById(user.getId())).thenReturn(Optional.of(user));
        when(enrollments.findByStudentIdAndCourseId(user.getId(),course.getId())).thenReturn(Optional.of(enrollment));
        var response=new EnrollmentController(enrollments,users,access,new CourseMapper()).enroll(course.getId());
        assertEquals(enrollment.getId(),response.enrollmentId());verify(enrollments).saveAndFlush(enrollment);
    }
}
