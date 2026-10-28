package com.Lumina.service;

import com.Lumina.dto.video.*;
import com.Lumina.entity.content.*;
import com.Lumina.exception.*;
import com.Lumina.repository.VideoRepository;
import com.Lumina.repository.content.*;
import com.Lumina.service.content.ContentAccessService;
import com.Lumina.util.SecurityUtils;
import io.minio.*;
import io.minio.http.Method;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.io.InputStream;
import java.util.*;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class VideoUploadService {
    private static final long PART_SIZE = 16L * 1024 * 1024;
    private final MinioClient minioClient;
    private final VideoRepository videoRepository;
    private final LessonRepository lessonRepository;
    private final ContentAccessService access;
    private final VideoJobs jobs;
    private final MultipartStorage multipart;
    private final CourseRepository courses;
    private final EntityManager entityManager;
    @Value("${storage.bucket}") private String bucket;
    @Value("${storage.upload-url-expiry}") private int uploadExpiry;

    @Transactional
    public UploadUrlResponse generatePresignedUploadUrl(String name, String type, long size) {
        return generatePresignedUploadUrl(name, type, size, null);
    }
    @Transactional
    public UploadUrlResponse generatePresignedUploadUrl(String name, String type, long size, UUID lessonId) {
        Video video = initialize(name, type, size, lessonId);
        try {
            String url = minioClient.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.PUT).bucket(bucket).object(video.getObjectKey())
                    .expiry(uploadExpiry, TimeUnit.SECONDS).build());
            return new UploadUrlResponse(video.getId(), url, video.getObjectKey());
        } catch (Exception ex) { throw storageError(ex); }
    }

    @Transactional
    public MultipartUploadResponse initMultipart(String name, String type, long size, UUID lessonId) {
        Video video = initialize(name, type, size, lessonId);
        try {
            video.setUploadPartSize(PART_SIZE);
            video.setMultipartUploadId(multipart.begin(video));
            return response(video, List.of(), false);
        } catch (Exception ex) { throw storageError(ex); }
    }

    @Transactional(readOnly = true)
    public MultipartUploadResponse multipartStatus(UUID id) {
        Video video = owned(id);
        requireMultipart(video);
        try {
            boolean uploaded = video.isUploadCompleted() || stored(video);
            return response(video, uploaded ? List.of() : multipart.parts(video).stream().map(p -> p.partNumber()).toList(), uploaded);
        } catch (Exception ex) { throw storageError(ex); }
    }

    @Transactional(readOnly = true)
    public String partUrl(UUID id, int number) {
        Video video = owned(id);
        requireMultipart(video);
        if (video.getStatus() != VideoStatus.UPLOADING || video.isUploadCompleted())
            throw new IllegalStateException("This upload is no longer accepting parts");
        if (number < 1 || number > partCount(video)) throw new IllegalArgumentException("Invalid part number");
        try { return multipart.sign(video, number); }
        catch (Exception ex) { throw storageError(ex); }
    }

    @Transactional
    public void completeMultipart(UUID id) {
        Video video = lockOwned(id);
        requireMultipart(video);
        if (video.getStatus() == VideoStatus.PROCESSING || video.getStatus() == VideoStatus.READY) return;
        try {
            // A previous completion may have reached storage before its database transaction failed.
            if (!stored(video)) {
                var parts = multipart.parts(video).stream().sorted(Comparator.comparingInt(p -> p.partNumber())).toList();
                if (parts.size() != partCount(video)) throw new IllegalArgumentException("Some video parts are missing");
                for (int i = 0; i < parts.size(); i++) {
                    long expected = Math.min(video.getUploadPartSize(), video.getFileSizeBytes() - i * video.getUploadPartSize());
                    if (parts.get(i).partNumber() != i + 1 || parts.get(i).partSize() != expected)
                        throw new IllegalArgumentException("A video part is incomplete; retry the upload");
                }
                multipart.complete(video, parts);
            }
            verifyStored(video);
            video.setUploadCompleted(true);
            jobs.enqueue(video);
        } catch (IllegalArgumentException ex) { throw ex; }
        catch (Exception ex) { throw storageError(ex); }
    }

    private Video initialize(String name, String type, long size, UUID lessonId) {
        if (size < 1 || size > 2L * 1024 * 1024 * 1024) throw new IllegalArgumentException("Videos must be between 1 byte and 2 GB.");
        if (name == null || name.isBlank() || name.length() > 255) throw new IllegalArgumentException("Invalid filename");
        if (!Set.of("video/mp4", "video/quicktime", "video/x-matroska", "video/webm").contains(type))
            throw new IllegalArgumentException("Choose an MP4, MOV, MKV, or WebM video.");
        UUID owner = SecurityUtils.getCurrentUserId();
        if (owner == null) throw new UnauthorizedException("Log in before uploading.");
        Lesson lesson = null;
        if (lessonId != null) {
            lesson = lessonRepository.findById(lessonId).orElseThrow(() -> new ResourceNotFoundException("Lesson not found"));
            access.lockOwner(lesson.getCourse().getId());
            entityManager.refresh(lesson);
            if (lesson.getVideo() != null) throw new IllegalStateException("This lesson already has a video. Resume it or remove it before replacing.");
        }
        try {
            if (!minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucket).build()))
                minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
        } catch (Exception ex) { throw storageError(ex); }
        Video video = Video.builder().uploadedBy(owner).lesson(lesson).originalFilename(name)
                .contentType(type).fileSizeBytes(size).bucketName(bucket).build();
        videoRepository.saveAndFlush(video);
        String safe = name.replaceAll("[^a-zA-Z0-9._-]", "_");
        video.setObjectKey("raw/" + video.getId() + "/" + safe.substring(Math.max(0, safe.length() - 150)));
        if (lesson != null) lesson.setVideo(video);
        return video;
    }

    /** Legacy proxy endpoint retained for older clients. New clients use multipart direct uploads. */
    @Transactional
    public void uploadContent(UUID id, InputStream input, long size, String type) {
        Video video = lockOwned(id);
        if (video.getStatus() != VideoStatus.UPLOADING || video.getMultipartUploadId() != null)
            throw new IllegalStateException("This upload is no longer accepting a whole file.");
        if (size != video.getFileSizeBytes() || !video.getContentType().equals(type))
            throw new IllegalArgumentException("The video does not match the initialized upload.");
        try {
            minioClient.putObject(PutObjectArgs.builder().bucket(video.getBucketName()).object(video.getObjectKey())
                    .stream(input, size, -1).contentType(type).build());
        } catch (Exception ex) { throw storageError(ex); }
    }

    @Transactional
    public void processUploadedVideo(UUID id, String key) {
        Video video = lockOwned(id);
        if (key != null && !video.getObjectKey().equals(key)) throw new IllegalArgumentException("The upload key does not match this video.");
        if (video.getStatus() == VideoStatus.PROCESSING || video.getStatus() == VideoStatus.READY) return;
        verifyStored(video);
        video.setUploadCompleted(true);
        jobs.enqueue(video);
    }

    @Transactional(readOnly = true)
    public VideoStatusResponse status(UUID id) {
        Video video = owned(id);
        return new VideoStatusResponse(id, video.getLesson() == null ? null : video.getLesson().getId(),
                video.getStatus(), video.getDurationSeconds(), video.getProcessingError());
    }

    @Transactional
    public void remove(UUID id) {
        Video video = lockOwned(id);
        if (video.getStatus() == VideoStatus.PROCESSING) throw new IllegalStateException("Wait for processing to finish before replacing this video.");
        if (video.getMultipartUploadId() != null && !video.isUploadCompleted()) {
            try { if (!stored(video)) multipart.abort(video); }
            catch (Exception ex) { throw storageError(ex); }
        }
        if (video.getLesson() != null) {
            var lesson = video.getLesson();
            lesson.setStatus(LessonStatus.DRAFT); lesson.setVideo(null); lesson.setDurationSeconds(null);
            var course = lesson.getCourse();
            course.setPublishWhenReady(false);
            var content = lessonRepository.findByCourseIdOrderByPositionAscIdAsc(course.getId());
            course.setTotalDurationSeconds(content.stream().mapToInt(item -> item.getDurationSeconds() == null ? 0 : item.getDurationSeconds()).sum());
        }
        videoRepository.delete(video);
    }

    private Video lockOwned(UUID id) {
        videoRepository.courseId(id).ifPresent(courseId -> courses.lockById(courseId));
        Video video = videoRepository.lockById(id).orElseThrow(() -> new ResourceNotFoundException("Video not found"));
        authorize(video);
        return video;
    }
    private Video owned(UUID id) {
        Video video = videoRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Video not found"));
        authorize(video); return video;
    }
    private void authorize(Video video) {
        UUID user = SecurityUtils.getCurrentUserId();
        if (user == null) throw new UnauthorizedException("Log in to manage this upload.");
        if (video.getLesson() != null) access.requireOwner(video.getLesson().getCourse().getId());
        else if (!user.equals(video.getUploadedBy())) throw new UnauthorizedException("This upload belongs to another mentor.");
    }
    private void verifyStored(Video video) {
        try {
            var stat = minioClient.statObject(StatObjectArgs.builder().bucket(video.getBucketName()).object(video.getObjectKey()).build());
            if (stat.size() != video.getFileSizeBytes()) throw new IllegalArgumentException("The uploaded video is incomplete.");
        } catch (IllegalArgumentException ex) { throw ex; }
        catch (Exception ex) { throw new IllegalStateException("Upload the video file before confirming it.", ex); }
    }
    private boolean stored(Video video) throws Exception {
        try {
            var stat = minioClient.statObject(StatObjectArgs.builder().bucket(video.getBucketName()).object(video.getObjectKey()).build());
            if (stat.size() != video.getFileSizeBytes()) throw new IllegalArgumentException("Stored video size does not match this upload");
            return true;
        } catch (io.minio.errors.ErrorResponseException ex) {
            if (Set.of("NoSuchKey", "NoSuchObject", "NotFound").contains(ex.errorResponse().code())) return false;
            throw ex;
        }
    }
    private void requireMultipart(Video video) {
        if (video.getMultipartUploadId() == null) throw new IllegalStateException("This is a legacy upload; remove it and select the video again.");
    }
    private int partCount(Video video) { return (int)((video.getFileSizeBytes() + video.getUploadPartSize() - 1) / video.getUploadPartSize()); }
    private MultipartUploadResponse response(Video video, List<Integer> parts, boolean uploaded) {
        return new MultipartUploadResponse(video.getId(), video.getUploadPartSize(), partCount(video), video.getOriginalFilename(),
                video.getFileSizeBytes(), video.getContentType(), parts, uploaded, video.getStatus());
    }
    private IllegalStateException storageError(Exception ex) { return new IllegalStateException("Video storage is unavailable. Please retry.", ex); }
}
