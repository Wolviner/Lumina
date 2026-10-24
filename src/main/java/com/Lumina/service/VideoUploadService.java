package com.Lumina.service;

import com.Lumina.dto.video.*;
import com.Lumina.entity.content.*;
import com.Lumina.exception.*;
import com.Lumina.repository.VideoRepository;
import com.Lumina.repository.content.LessonRepository;
import com.Lumina.service.content.ContentAccessService;
import com.Lumina.util.SecurityUtils;
import io.minio.*;
import io.minio.http.Method;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.io.InputStream;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class VideoUploadService {
    private final MinioClient minioClient;
    private final VideoRepository videoRepository;
    private final LessonRepository lessonRepository;
    private final ContentAccessService access;
    private final VideoProcessingService processor;
    @Value("${storage.bucket}") private String bucket;
    @Value("${storage.upload-url-expiry}") private int uploadExpiry;

    @Transactional
    public UploadUrlResponse generatePresignedUploadUrl(String fileName, String contentType, long fileSize) {
        return generatePresignedUploadUrl(fileName, contentType, fileSize, null);
    }

    @Transactional
    public UploadUrlResponse generatePresignedUploadUrl(String fileName, String contentType, long fileSize, UUID lessonId) {
        if (fileSize < 1 || fileSize > 2L * 1024 * 1024 * 1024)
            throw new IllegalArgumentException("Videos must be between 1 byte and 2 GB.");
        if (!java.util.Set.of("video/mp4", "video/quicktime", "video/x-matroska", "video/webm").contains(contentType))
            throw new IllegalArgumentException("Choose an MP4, MOV, MKV, or WebM video.");
        Lesson lesson = null;
        if (lessonId != null) {
            lesson = lessonRepository.findById(lessonId).orElseThrow(() -> new ResourceNotFoundException("Lesson not found"));
            access.requireOwner(lesson.getCourse().getId());
            if (lesson.getVideo() != null) throw new IllegalStateException("This lesson already has a video. Remove it before uploading a replacement.");
        }
        UUID owner = SecurityUtils.getCurrentUserId();
        if (owner == null) throw new UnauthorizedException("Log in before uploading.");
        var video = Video.builder().uploadedBy(owner).lesson(lesson).originalFilename(fileName)
                .contentType(contentType).fileSizeBytes(fileSize).bucketName(bucket).build();
        videoRepository.saveAndFlush(video);
        String safeName = fileName.replaceAll("[^a-zA-Z0-9._-]", "_");
        safeName = safeName.substring(Math.max(0, safeName.length() - 150));
        video.setObjectKey("raw/" + video.getId() + "/" + safeName);
        if (lesson != null) lesson.setVideo(video);
        try {
            ensureBucket();
            String url = minioClient.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.PUT).bucket(bucket).object(video.getObjectKey())
                    .expiry(uploadExpiry, TimeUnit.SECONDS).build());
            return new UploadUrlResponse(video.getId(), url, video.getObjectKey());
        } catch (Exception ex) { throw new IllegalStateException("Video storage is unavailable. Please try again.", ex); }
    }

    @Transactional(readOnly = true)
    public void uploadContent(UUID videoId, InputStream input, long size, String contentType) {
        Video video = owned(videoId);
        if (video.getStatus() != VideoStatus.UPLOADING) throw new IllegalStateException("This upload is no longer accepting a file.");
        if (size != video.getFileSizeBytes() || !video.getContentType().equals(contentType))
            throw new IllegalArgumentException("The video does not match the initialized upload.");
        try {
            minioClient.putObject(PutObjectArgs.builder().bucket(video.getBucketName()).object(video.getObjectKey())
                    .stream(input, size, -1).contentType(contentType).build());
        } catch (Exception ex) { throw new IllegalStateException("Video upload failed. Please retry the file transfer.", ex); }
    }

    // Validation and the state transition happen before dispatching the async worker.
    @Transactional
    public void processUploadedVideo(UUID videoId, String objectKey) {
        Video video = owned(videoId);
        if (objectKey == null) objectKey = video.getObjectKey();
        if (!video.getObjectKey().equals(objectKey)) throw new IllegalArgumentException("The upload key does not match this video.");
        if (video.getStatus() == VideoStatus.PROCESSING || video.getStatus() == VideoStatus.READY) return;
        try {
            var stored = minioClient.statObject(StatObjectArgs.builder().bucket(video.getBucketName()).object(objectKey).build());
            if (stored.size() != video.getFileSizeBytes()) throw new IllegalArgumentException("The uploaded video is incomplete.");
        } catch (IllegalArgumentException ex) { throw ex; }
        catch (Exception ex) { throw new IllegalStateException("Upload the video file before confirming it.", ex); }
        if (videoRepository.claimProcessing(videoId) == 1) {
            if (org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
                org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                    new org.springframework.transaction.support.TransactionSynchronization() {
                        @Override public void afterCommit() { processor.process(videoId); }
                    });
            } else processor.process(videoId);
        }
    }

    @Transactional(readOnly = true)
    public VideoStatusResponse status(UUID id) {
        Video video = owned(id);
        return new VideoStatusResponse(id, video.getLesson() == null ? null : video.getLesson().getId(),
                video.getStatus(), video.getDurationSeconds(), video.getProcessingError());
    }

    @Transactional
    public void remove(UUID id) {
        Video video = owned(id);
        if (video.getStatus() == VideoStatus.PROCESSING) throw new IllegalStateException("Wait for processing to finish before replacing this video.");
        if (video.getLesson() != null) {
            var lesson = video.getLesson();
            access.requireOwner(lesson.getCourse().getId());
            lesson.setStatus(LessonStatus.DRAFT);
            lesson.setVideo(null);
            lesson.setDurationSeconds(null);
            var course = lesson.getCourse();
            var content = lessonRepository.findByCourseIdOrderByPositionAscIdAsc(course.getId());
            course.setTotalDurationSeconds(content.stream().mapToInt(item -> item.getDurationSeconds() == null ? 0 : item.getDurationSeconds()).sum());
        }
        // Keep raw storage objects for recovery; a retention job may remove unreferenced objects.
        videoRepository.delete(video);
    }

    private Video owned(UUID id) {
        Video video = videoRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Video not found"));
        UUID current = SecurityUtils.getCurrentUserId();
        if (current == null) throw new UnauthorizedException("Log in to manage this upload.");
        if (video.getLesson() != null) access.requireOwner(video.getLesson().getCourse().getId());
        else if (!current.equals(video.getUploadedBy())) throw new UnauthorizedException("This upload belongs to another mentor.");
        return video;
    }

    private void ensureBucket() throws Exception {
        if (!minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucket).build()))
            minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
    }
}
