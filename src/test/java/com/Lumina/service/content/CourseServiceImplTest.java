package com.Lumina.service.content;

import com.Lumina.dto.course.*;
import com.Lumina.entity.content.*;
import com.Lumina.entity.identity.User;
import com.Lumina.exception.ResourceNotFoundException;
import com.Lumina.mapper.CourseMapper;
import com.Lumina.repository.UserRepository;
import com.Lumina.repository.content.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.core.context.SecurityContextHolder;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CourseServiceImplTest {
    @Mock CourseRepository courses;
    @Mock UserRepository users;
    @Mock TagRepository tags;
    @Mock CategoryRepository categories;
    @Mock CoursePublication publication;
    @Spy CourseMapper mapper = new CourseMapper();
    @InjectMocks CourseServiceImpl service;
    UUID owner = UUID.randomUUID();
    Course course = Course.builder().id(UUID.randomUUID()).title("Java").slug("java")
            .mentor(User.builder().id(owner).build()).build();

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void emptyCourseCannotBePublished() {
        when(courses.lockById(course.getId())).thenReturn(Optional.of(course));
        assertThrows(IllegalStateException.class, () -> service.publishCourse(course.getId(), owner));
        verify(courses, never()).saveAndFlush(any());
    }

    @Test void publicSearchCannotRequestDrafts() {
        CourseSearchRequest request = new CourseSearchRequest();
        request.setIsPublished(false);
        when(courses.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());
        service.searchCourses(request, PageRequest.of(0, 12));
        assertTrue(request.getIsPublished());
    }
    @Test void adminSearchCanIncludeDrafts() {
        ContentTestSupport.authenticate(owner, "ADMIN");
        CourseSearchRequest request = new CourseSearchRequest();
        when(courses.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());
        service.searchCourses(request, PageRequest.of(0, 12));
        assertNull(request.getIsPublished());
    }
    @Test void invalidPriceRangeRejected() {
        CourseSearchRequest request = new CourseSearchRequest();
        request.setMinPrice(BigDecimal.TEN);
        request.setMaxPrice(BigDecimal.ONE);
        assertThrows(IllegalArgumentException.class, () -> service.searchCourses(request, PageRequest.of(0, 12)));
        verifyNoInteractions(courses);
    }
    @Test void staleClientVersionRejectedBeforeMutation() {
        when(courses.lockById(course.getId())).thenReturn(Optional.of(course));
        CourseUpdateRequest request = new CourseUpdateRequest();
        request.setVersion(9L);
        request.setTitle("Changed");
        assertThrows(ObjectOptimisticLockingFailureException.class,
                () -> service.updateCourse(course.getId(), request, owner));
        assertEquals("Java", course.getTitle());
        verify(courses, never()).saveAndFlush(any());
    }
    @Test void unchangedTitleKeepsSlug() {
        when(courses.lockById(course.getId())).thenReturn(Optional.of(course));
        when(courses.saveAndFlush(course)).thenReturn(course);
        CourseUpdateRequest request = new CourseUpdateRequest();
        request.setTitle("Java");
        assertEquals("java", service.updateCourse(course.getId(), request, owner).getSlug());
        verify(courses, never()).isSlugTaken(anyString(), any());
    }
    @Test void deletionPreservesChildEntities() {
        when(courses.lockById(course.getId())).thenReturn(Optional.of(course));
        service.deleteCourse(course.getId(), owner);
        assertTrue(course.getIsDeleted());
        verify(courses).save(course);
        verify(courses, never()).delete(any(Course.class));
    }
    @Test void categoryMustExistOnCreate() {
        when(users.findById(owner)).thenReturn(Optional.of(course.getMentor()));
        CourseCreateRequest request = request();
        request.setCategoryId(UUID.randomUUID());
        assertThrows(ResourceNotFoundException.class, () -> service.createCourse(request, owner));
        verify(courses, never()).saveAndFlush(any());
    }
    @Test void createReservesDeletedSlugsAndDefaultsLanguage() {
        when(users.findById(owner)).thenReturn(Optional.of(course.getMentor()));
        when(courses.existsSlugIncludingDeleted("java")).thenReturn(true);
        when(courses.saveAndFlush(any(Course.class))).thenAnswer(invocation -> invocation.getArgument(0));
        CourseResponse response = service.createCourse(request(), owner);
        assertEquals("java-1", response.getSlug());
        assertEquals("en", response.getLanguage());
        assertEquals(CourseStatus.DRAFT, response.getStatus());
    }
    private CourseCreateRequest request() {
        CourseCreateRequest request = new CourseCreateRequest();
        request.setTitle("Java"); request.setDescription("Learn Java");
        request.setLevel(CourseLevel.BEGINNER); request.setPrice(BigDecimal.ZERO);
        return request;
    }
}
