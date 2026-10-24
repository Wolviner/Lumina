package com.Lumina.service.content;

import com.Lumina.service.*;
import com.Lumina.entity.content.*;
import com.Lumina.exception.UnauthorizedException;
import com.Lumina.repository.VideoRepository;
import com.Lumina.repository.content.LessonRepository;
import io.minio.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@ExtendWith(MockitoExtension.class)
class VideoUploadServiceTest {
    @Mock MinioClient minio;
    @Mock VideoRepository videos;
    @Mock LessonRepository lessons;
    @Mock ContentAccessService access;
    @Mock VideoProcessingService processor;
    @InjectMocks VideoUploadService service;
    UUID owner = UUID.randomUUID();
    Video video = Video.builder().id(UUID.randomUUID()).uploadedBy(owner).bucketName("test")
            .objectKey("raw/owned/input.mp4").contentType("video/mp4").fileSizeBytes(120L).build();

    @BeforeEach void setup() { ContentTestSupport.authenticate(owner,"MENTOR"); ReflectionTestUtils.setField(service,"bucket","test"); }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    void storedVideo() { when(videos.findById(video.getId())).thenReturn(Optional.of(video)); }
    void uploaded(long size) throws Exception {
        storedVideo(); StatObjectResponse stat=mock(StatObjectResponse.class);
        when(stat.size()).thenReturn(size); when(minio.statObject(any(StatObjectArgs.class))).thenReturn(stat);
    }
    @Test void confirmRejectsAnotherObjectKeyBeforeStorageAccess() {
        storedVideo();
        assertThrows(IllegalArgumentException.class,()->service.processUploadedVideo(video.getId(),"raw/another/file.mp4"));
        verifyNoInteractions(minio,processor);
    }
    @Test void incompleteUploadCannotStartConversion() throws Exception {
        uploaded(119);
        assertThrows(IllegalArgumentException.class,()->service.processUploadedVideo(video.getId(),null));
        verifyNoInteractions(processor); verify(videos,never()).claimProcessing(any());
    }
    @Test void confirmedUploadIsClaimedBeforeDispatch() throws Exception {
        uploaded(120);when(videos.claimProcessing(video.getId())).thenReturn(1);
        service.processUploadedVideo(video.getId(),null);
        InOrder order=inOrder(videos,processor);order.verify(videos).findById(video.getId());
        order.verify(videos).claimProcessing(video.getId());order.verify(processor).process(video.getId());
    }
    @Test void concurrentConfirmationDoesNotDispatchTwice() throws Exception {
        uploaded(120);when(videos.claimProcessing(video.getId())).thenReturn(0);
        service.processUploadedVideo(video.getId(),null);verifyNoInteractions(processor);
    }
    @Test void processingConfirmationIsIdempotent() {
        storedVideo();video.setStatus(VideoStatus.PROCESSING);
        service.processUploadedVideo(video.getId(),null);verifyNoInteractions(minio,processor);
    }
    @Test void unattachedVideoStillBelongsToItsUploader() {
        storedVideo();ContentTestSupport.authenticate(UUID.randomUUID(),"MENTOR");
        assertThrows(UnauthorizedException.class,()->service.status(video.getId()));
        verifyNoInteractions(minio);
    }
    @Test void initializedFileSizeAndTypeCannotBeChangedDuringTransfer() {
        storedVideo();
        assertThrows(IllegalArgumentException.class,()->service.uploadContent(video.getId(),java.io.InputStream.nullInputStream(),121,"video/mp4"));
        verifyNoInteractions(minio);
    }
    @Test void replacementWaitsForProcessingToFinish() {
        storedVideo();video.setStatus(VideoStatus.PROCESSING);
        assertThrows(IllegalStateException.class,()->service.remove(video.getId()));
        verify(videos,never()).delete(any(Video.class));
    }
}
