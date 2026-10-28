package com.Lumina.service.content;

import com.Lumina.service.*;
import com.Lumina.entity.content.*;
import com.Lumina.exception.UnauthorizedException;
import com.Lumina.repository.VideoRepository;
import io.minio.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@ExtendWith(MockitoExtension.class)
class VideoUploadServiceTest {
    @Mock MinioClient minioClient;
    @Mock VideoRepository videoRepository;
    @Mock VideoJobs jobs;
    @Mock MultipartStorage multipart;
    @InjectMocks VideoUploadService service;
    UUID owner = UUID.randomUUID();
    Video video = Video.builder().id(UUID.randomUUID()).uploadedBy(owner).bucketName("test")
            .objectKey("raw/owned/input.mp4").contentType("video/mp4").fileSizeBytes(120L).build();
    @BeforeEach void setup() { ContentTestSupport.authenticate(owner,"MENTOR"); }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    void locked() { when(videoRepository.lockById(video.getId())).thenReturn(Optional.of(video)); }
    void uploaded(long size) throws Exception {
        locked(); StatObjectResponse stat=mock(StatObjectResponse.class);
        when(stat.size()).thenReturn(size); when(minioClient.statObject(any(StatObjectArgs.class))).thenReturn(stat);
    }
    @Test void confirmRejectsAnotherObjectKeyBeforeStorageAccess() {
        locked();
        assertThrows(IllegalArgumentException.class,()->service.processUploadedVideo(video.getId(),"raw/another/file.mp4"));
        verifyNoInteractions(minioClient,jobs);
    }
    @Test void incompleteUploadCannotCreateJob() throws Exception {
        uploaded(119);
        assertThrows(IllegalArgumentException.class,()->service.processUploadedVideo(video.getId(),null));
        verifyNoInteractions(jobs);
    }
    @Test void confirmationCreatesDurableJobAfterStorageVerification() throws Exception {
        uploaded(120);
        service.processUploadedVideo(video.getId(),null);
        assertTrue(video.isUploadCompleted());
        InOrder order=inOrder(minioClient,jobs);
        order.verify(minioClient).statObject(any(StatObjectArgs.class)); order.verify(jobs).enqueue(video);
    }
    @Test void processingConfirmationIsIdempotent() {
        locked();video.setStatus(VideoStatus.PROCESSING);
        service.processUploadedVideo(video.getId(),null);verifyNoInteractions(minioClient,jobs);
    }
    @Test void unattachedVideoStillBelongsToItsUploader() {
        when(videoRepository.findById(video.getId())).thenReturn(Optional.of(video));
        ContentTestSupport.authenticate(UUID.randomUUID(),"MENTOR");
        assertThrows(UnauthorizedException.class,()->service.status(video.getId()));
        verifyNoInteractions(minioClient);
    }
    @Test void initializedFileSizeAndTypeCannotBeChangedDuringTransfer() {
        locked();
        assertThrows(IllegalArgumentException.class,()->service.uploadContent(video.getId(),java.io.InputStream.nullInputStream(),121,"video/mp4"));
        verifyNoInteractions(minioClient);
    }
    @Test void replacementWaitsForProcessingToFinish() {
        locked();video.setStatus(VideoStatus.PROCESSING);
        assertThrows(IllegalStateException.class,()->service.remove(video.getId()));
        verify(videoRepository,never()).delete(any(Video.class));
    }
    @Test void multipartCompletionIsIdempotentAfterProcessingStarts() {
        locked(); video.setMultipartUploadId("upload"); video.setStatus(VideoStatus.PROCESSING);
        service.completeMultipart(video.getId());
        verifyNoInteractions(multipart, jobs, minioClient);
    }
    @Test void completedStorageObjectRecoversDatabaseFailure() throws Exception {
        uploaded(120); video.setMultipartUploadId("upload");
        service.completeMultipart(video.getId());
        verify(multipart,never()).complete(any(),any()); verify(jobs).enqueue(video);
        assertTrue(video.isUploadCompleted());
    }

    void missingObject() throws Exception {
        var missing=mock(io.minio.errors.ErrorResponseException.class);
        var response=mock(io.minio.messages.ErrorResponse.class);
        when(response.code()).thenReturn("NoSuchKey");when(missing.errorResponse()).thenReturn(response);
        when(minioClient.statObject(any(StatObjectArgs.class))).thenThrow(missing);
    }
    io.minio.messages.Part part(int number,long size) {
        var part=mock(io.minio.messages.Part.class);
        when(part.partNumber()).thenReturn(number);when(part.partSize()).thenReturn(size);return part;
    }
    @Test void missingMultipartPartsCannotBeFinalized() throws Exception {
        locked();video.setMultipartUploadId("upload");video.setUploadPartSize(100L);missingObject();
        when(multipart.parts(video)).thenReturn(List.of());
        assertThrows(IllegalArgumentException.class,()->service.completeMultipart(video.getId()));
        verify(multipart,never()).complete(any(),any());verifyNoInteractions(jobs);
    }
    @Test void wrongSizeMultipartPartCannotBeFinalized() throws Exception {
        locked();video.setMultipartUploadId("upload");video.setUploadPartSize(100L);missingObject();
        var parts=List.of(part(1,100),part(2,19));
        when(multipart.parts(video)).thenReturn(parts);
        assertThrows(IllegalArgumentException.class,()->service.completeMultipart(video.getId()));
        verify(multipart,never()).complete(any(),any());verifyNoInteractions(jobs);
    }
    @Test void multipartStatusCannotBeReadByAnotherMentor() {
        when(videoRepository.findById(video.getId())).thenReturn(Optional.of(video));
        ContentTestSupport.authenticate(UUID.randomUUID(),"MENTOR");
        assertThrows(UnauthorizedException.class,()->service.multipartStatus(video.getId()));
        verifyNoInteractions(multipart,minioClient);
    }
}
