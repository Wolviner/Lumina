package com.Lumina.service.content;

import com.Lumina.dto.content.LessonRequest;
import com.Lumina.entity.content.*;
import com.Lumina.entity.identity.User;
import com.Lumina.exception.ResourceNotFoundException;
import com.Lumina.repository.content.*;
import com.Lumina.repository.VideoRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@ExtendWith(MockitoExtension.class)
class LessonServiceImplTest {
    @Mock LessonRepository lessons;
    @Mock VideoRepository videos;
    @Mock CourseMaterialRepository materials;
    @Mock ContentAccessService access;
    @InjectMocks LessonServiceImpl service;
    Course course = Course.builder().id(UUID.randomUUID()).mentor(User.builder().id(UUID.randomUUID()).build()).build();

    @Test void publicCurriculumExcludesDraftLessons() {
        when(access.requireCourse(course.getId())).thenReturn(course);
        Lesson draft = Lesson.builder().course(course).build();
        Lesson published = Lesson.builder().course(course).status(LessonStatus.PUBLISHED).build();
        when(lessons.findByCourseIdOrderByPositionAscIdAsc(course.getId())).thenReturn(List.of(draft, published));
        assertEquals(1, service.list(course.getId()).size());
        verify(access).requireVisible(course);
    }
    @Test void publishRequiresReadyVideo() {
        when(access.requireOwner(course.getId())).thenReturn(course);
        LessonRequest request = new LessonRequest();
        request.setTitle("Lesson"); request.setStatus(LessonStatus.PUBLISHED);
        assertThrows(IllegalStateException.class, () -> service.create(course.getId(), request));
        verify(lessons, never()).saveAndFlush(any());
    }
    @Test void cannotAttachVideoFromAnotherLesson() {
        when(access.requireOwner(course.getId())).thenReturn(course);
        Video video = Video.builder().id(UUID.randomUUID()).lesson(Lesson.builder().id(UUID.randomUUID()).build()).build();
        when(videos.findById(video.getId())).thenReturn(Optional.of(video));
        LessonRequest request = new LessonRequest();
        request.setTitle("Lesson"); request.setVideoId(video.getId());
        assertThrows(IllegalStateException.class, () -> service.create(course.getId(), request));
    }
    @Test void cannotUpdateLessonUnderAnotherCourse() {
        UUID lessonId = UUID.randomUUID();
        when(access.requireOwner(course.getId())).thenReturn(course);
        assertThrows(ResourceNotFoundException.class, () -> service.update(course.getId(), lessonId, new LessonRequest()));
        verify(lessons, never()).saveAndFlush(any());
    }
    @Test void deleteDetachesResourcesAndRefreshesTotals() {
        when(access.requireOwner(course.getId())).thenReturn(course);
        Lesson lesson = Lesson.builder().id(UUID.randomUUID()).course(course).build();
        when(lessons.findByIdAndCourseId(lesson.getId(), course.getId())).thenReturn(Optional.of(lesson));
        CourseMaterial material = CourseMaterial.builder().lesson(lesson).course(course).build();
        when(materials.findByLessonId(lesson.getId())).thenReturn(List.of(material));
        when(lessons.findByCourseIdOrderByPositionAscIdAsc(course.getId()))
                .thenReturn(List.of(Lesson.builder().durationSeconds(123).build()));
        service.delete(course.getId(), lesson.getId());
        assertNull(material.getLesson());
        assertEquals(1, course.getTotalLessons());
        assertEquals(123, course.getTotalDurationSeconds());
    }
}
