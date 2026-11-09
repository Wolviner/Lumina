package com.Lumina.service;

import com.Lumina.entity.content.*;
import com.Lumina.entity.identity.User;
import com.Lumina.exception.UnauthorizedException;
import com.Lumina.repository.VideoRepository;
import com.Lumina.repository.content.LessonRepository;
import com.Lumina.service.content.ContentAccessService;
import io.minio.MinioClient;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VideoStreamServiceTest {
    @Mock MinioClient minio;
    @Mock VideoRepository videos;
    @Mock LessonRepository lessons;
    @Mock ContentAccessService access;
    @Mock com.Lumina.service.academy.AcademyService academy;
    @InjectMocks VideoStreamService service;
    UUID id=UUID.randomUUID();
    Course course=Course.builder().id(UUID.randomUUID()).mentor(User.builder().id(UUID.randomUUID()).build())
            .status(CourseStatus.PUBLISHED).publishedAt(Instant.now()).build();
    Lesson lesson=Lesson.builder().course(course).status(LessonStatus.PUBLISHED).isFreePreview(true).build();
    Video video=Video.builder().id(id).status(VideoStatus.READY).encryptionKey("000102030405060708090a0b0c0d0e0f").build();
    void media() {
        when(videos.findById(id)).thenReturn(Optional.of(video));
        when(lessons.findByVideoId(id)).thenReturn(Optional.of(lesson));
        when(access.requireCourse(course.getId())).thenReturn(course);
    }
    @Test void publicPreviewRewritesEveryPlaylistAndKeyToPublicScopedRoutes() {
        String master=service.rewrite(id,"master.m3u8","#EXTM3U\n720p/playlist.m3u8\n",true);
        assertTrue(master.contains("/api/v1/videos/"+id+"/preview/720p/playlist.m3u8"));
        String child=service.rewrite(id,"720p/playlist.m3u8","#EXT-X-KEY:METHOD=AES-128,URI=\"old-key\"\npart0.ts\n",true);
        assertTrue(child.contains("URI=\"/api/v1/videos/"+id+"/preview/key\""));
        assertTrue(child.contains("/preview/720p/part0.ts"));
    }
    @Test void previewKeyRequiresPublishedCourseAndPreviewLesson() {
        media();lesson.setIsFreePreview(false);
        assertThrows(UnauthorizedException.class,()->service.getPreviewFile(id,"key"));verifyNoInteractions(minio);
    }
    @Test void draftCourseNeverExposesPreviewKey() {
        media();course.setStatus(CourseStatus.DRAFT);
        assertThrows(UnauthorizedException.class,()->service.getPreviewFile(id,"key"));
    }
    @Test void previewKeyHasSixteenBytesAndNeverRequiresEnrollment() {
        media();assertEquals(16,service.getPreviewFile(id,"key").length);
        verify(access,never()).requireLearningAccess(course);
    }
    @Test void normalKeyEnforcesEnrollmentOnEveryRequest() {
        media();doThrow(new UnauthorizedException("Enroll first")).when(access).requireLearningAccess(course);
        assertThrows(UnauthorizedException.class,()->service.getHlsFile(id,"key",null));verifyNoInteractions(minio);
    }
    @Test void traversalIsRejectedBeforeFetchingStorage() {
        assertThrows(IllegalArgumentException.class,()->service.getPreviewFile(id,"../other/master.m3u8"));
        verifyNoInteractions(minio,videos,lessons);
    }
    @Test void standaloneRecordingRequiresAcademyAccessBeforeServingKey() {
        when(videos.findById(id)).thenReturn(Optional.of(video));
        when(lessons.findByVideoId(id)).thenReturn(Optional.empty());
        doThrow(new UnauthorizedException("Wrong batch")).when(academy).requireVideo(id);
        assertThrows(UnauthorizedException.class,()->service.getHlsFile(id,"key",null));
        verifyNoInteractions(minio);
    }
    @Test void standaloneAcademyRecordingNeverAllowsPublicPreview() {
        when(videos.findById(id)).thenReturn(Optional.of(video));
        when(lessons.findByVideoId(id)).thenReturn(Optional.empty());
        assertThrows(UnauthorizedException.class,()->service.getPreviewFile(id,"key"));
        verifyNoInteractions(minio,academy);
    }
}
