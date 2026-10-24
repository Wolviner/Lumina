package com.Lumina.service.content;

import com.Lumina.dto.content.MaterialRequest;
import com.Lumina.entity.content.*;
import com.Lumina.exception.*;
import com.Lumina.repository.content.*;
import io.minio.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@ExtendWith(MockitoExtension.class)
class MaterialServiceImplTest {
    @Mock CourseMaterialRepository materials;
    @Mock LessonRepository lessons;
    @Mock ContentAccessService access;
    @Mock MinioClient minio;
    @InjectMocks MaterialServiceImpl service;
    Course course = Course.builder().id(UUID.randomUUID()).build();
    CourseMaterial material = CourseMaterial.builder().id(UUID.randomUUID()).course(course)
            .bucketName("courses").objectKey("materials/guide.pdf").build();

    private void setupRead() {
        when(access.requireCourse(course.getId())).thenReturn(course);
        when(materials.findByIdAndCourseId(material.getId(), course.getId())).thenReturn(Optional.of(material));
    }
    @Test void enrolledMaterialChecksLearningAccess() {
        setupRead();
        service.get(course.getId(), material.getId());
        verify(access).requireLearningAccess(course);
    }
    @Test void freeMaterialChecksCourseVisibility() {
        setupRead(); material.setAccessType(AccessType.FREE);
        service.get(course.getId(), material.getId());
        verify(access).requireVisible(course);
        verify(access, never()).requireLearningAccess(any());
    }
    @Test void nonDownloadableMaterialNeverGeneratesUrl() {
        setupRead(); material.setIsDownloadable(false);
        assertThrows(UnauthorizedException.class, () -> service.download(course.getId(), material.getId()));
        verifyNoInteractions(minio);
    }
    @Test void deniedEnrollmentNeverGeneratesUrl() {
        setupRead();
        doThrow(new UnauthorizedException("Enrollment required")).when(access).requireLearningAccess(course);
        assertThrows(UnauthorizedException.class, () -> service.download(course.getId(), material.getId()));
        verifyNoInteractions(minio);
    }
    @Test void authorizedDownloadExpiresAndCountsOnce() throws Exception {
        setupRead();
        when(minio.getPresignedObjectUrl(any(GetPresignedObjectUrlArgs.class))).thenReturn("https://storage/download");
        var result = service.download(course.getId(), material.getId());
        assertEquals(300, result.expiresInSeconds());
        assertEquals("https://storage/download", result.url());
        verify(materials).incrementDownloadCount(material.getId());
    }
    @Test void lessonMustBelongToSameCourse() {
        when(access.requireOwner(course.getId())).thenReturn(course);
        MaterialRequest request = new MaterialRequest(); request.setLessonId(UUID.randomUUID());
        assertThrows(ResourceNotFoundException.class, () -> service.create(course.getId(), request));
        verify(materials, never()).saveAndFlush(any());
    }
    @Test void publicFileInDraftLessonCannotBeDownloaded() {
        setupRead();material.setAccessType(AccessType.FREE);
        material.setLesson(Lesson.builder().status(LessonStatus.DRAFT).build());
        assertThrows(UnauthorizedException.class, () -> service.download(course.getId(), material.getId()));
        verifyNoInteractions(minio);
    }
}
